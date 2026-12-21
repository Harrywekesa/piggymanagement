package com.phms.app.domain.engine

import com.phms.app.data.local.dao.*
import com.phms.app.data.local.entity.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import java.util.concurrent.TimeUnit

object WithdrawalTracker {
    /**
     * Checks if a pig is currently under active drug withdrawal.
     * Hard blocks sales if active!
     */
    suspend fun isWithdrawalActive(pigId: Long, healthDao: HealthDao, currentTimeMs: Long = System.currentTimeMillis()): Boolean {
        val events = healthDao.getEventsForPigSync(pigId)
        for (event in events) {
            if (event.withdrawal_days > 0) {
                val withdrawalEndMs = event.date + TimeUnit.DAYS.toMillis(event.withdrawal_days.toLong())
                if (currentTimeMs < withdrawalEndMs) {
                    return true
                }
            }
        }
        return false
    }

    suspend fun getWithdrawalEndDateMs(pigId: Long, healthDao: HealthDao): Long? {
        val events = healthDao.getEventsForPigSync(pigId)
        var maxEndMs: Long? = null
        val now = System.currentTimeMillis()
        for (event in events) {
            if (event.withdrawal_days > 0) {
                val endMs = event.date + TimeUnit.DAYS.toMillis(event.withdrawal_days.toLong())
                if (endMs > now) {
                    if (maxEndMs == null || endMs > maxEndMs) {
                        maxEndMs = endMs
                    }
                }
            }
        }
        return maxEndMs
    }
}

object OutbreakDetector {
    /**
     * Outbreak detection rule:
     * Flag critical alert if >= 2 pigs in the same pen show symptoms within a 48-hour window.
     */
    suspend fun detectOutbreaks(healthDao: HealthDao, currentTimeMs: Long = System.currentTimeMillis()): List<Long> {
        val windowStartMs = currentTimeMs - TimeUnit.HOURS.toMillis(48)
        val recentSymptoms = healthDao.getSymptomsSince(windowStartMs)

        // Group by pen_id
        val penGroupMap = recentSymptoms.groupBy { it.pen_id }
        val outbreakPenIds = mutableListOf<Long>()

        for ((penId, symptomsInPen) in penGroupMap) {
            val distinctPigCount = symptomsInPen.map { it.pig_id }.distinct().size
            if (distinctPigCount >= 2) {
                outbreakPenIds.add(penId)
            }
        }
        return outbreakPenIds
    }
}

class PromotionEngine(
    private val pigDao: PigDao,
    private val growthStageDao: GrowthStageDao,
    private val alertDao: AlertDao
) {
    suspend fun checkAndGeneratePromotionAlerts(currentTimeMs: Long = System.currentTimeMillis()) {
        val activePigs = pigDao.getActivePigsSync()
        val stages = growthStageDao.getAllStagesSync().sortedBy { it.display_order }

        for (pig in activePigs) {
            val currentStage = stages.find { it.id == pig.current_stage_id } ?: continue
            val nextStage = stages.find { it.display_order == currentStage.display_order + 1 } ?: continue

            val weights = pigDao.getWeightsForPigSync(pig.id)
            val latestWeight = weights.firstOrNull()?.weight_kg ?: 0.0

            val ageMs = currentTimeMs - pig.birth_date
            val ageWeeks = (ageMs / (1000L * 60 * 60 * 24 * 7)).toInt()

            val ageReady = ageWeeks >= nextStage.min_age_weeks
            val weightReady = latestWeight >= nextStage.min_weight_kg

            if (ageReady || weightReady) {
                // Deduplicate: Don't insert if active promotion alert already exists for this pig
                val existingAlert = alertDao.getActiveAlertForPig("Promotion Ready", pig.id)
                if (existingAlert == null) {
                    alertDao.insertAlert(
                        AlertEntity(
                            type = "Promotion Ready",
                            priority = "Medium",
                            related_pig_id = pig.id,
                            message = "Pig Tag #${pig.tag_number} is ready for promotion from ${currentStage.name} to ${nextStage.name} (Weight: ${latestWeight}kg, Age: ${ageWeeks}w).",
                            created_date = currentTimeMs
                        )
                    )
                }
            }
        }
    }

    suspend fun promotePig(pigId: Long, newStageId: Long, newPenId: Long?, user: String = "Manager", notes: String? = null): Boolean {
        val pig = pigDao.getPigById(pigId) ?: return false
        val oldStageId = pig.current_stage_id
        val weights = pigDao.getWeightsForPigSync(pigId)
        val latestWeight = weights.firstOrNull()?.weight_kg ?: 0.0

        val now = System.currentTimeMillis()
        val ageWeeks = ((now - pig.birth_date) / (1000L * 60 * 60 * 24 * 7)).toInt()

        // 1. Update Pig
        pigDao.promotePig(pigId, newStageId, newPenId)

        // 2. Log History
        growthStageDao.insertStageHistory(
            PigStageHistoryEntity(
                pig_id = pigId,
                batch_id = pig.batch_id,
                old_stage_id = oldStageId,
                new_stage_id = newStageId,
                promotion_date = now,
                weight_at_promotion = latestWeight,
                age_at_promotion_weeks = ageWeeks,
                old_pen_id = pig.pen_id,
                new_pen_id = newPenId,
                promoted_by = user,
                notes = notes
            )
        )

        // 3. Log Pen Occupancy if pen changed
        if (newPenId != null && newPenId != pig.pen_id) {
            growthStageDao.insertOccupancy(
                PenOccupancyHistoryEntity(
                    pen_id = newPenId,
                    pig_id = pigId,
                    start_date = now,
                    reason = "promotion"
                )
            )
        }
        return true
    }

    suspend fun undoPromotion(historyId: Long): Boolean {
        val history = growthStageDao.getStageHistoryById(historyId) ?: return false
        val now = System.currentTimeMillis()
        // Enforce 24-hour reversal window constraint
        val isWithin24Hours = (now - history.promotion_date) <= TimeUnit.HOURS.toMillis(24)
        if (!isWithin24Hours || history.is_reversed) return false

        // Revert pig stage and pen
        pigDao.promotePig(history.pig_id, history.old_stage_id, history.old_pen_id)

        // Mark history as reversed
        growthStageDao.updateStageHistory(
            history.copy(is_reversed = true, reversal_date = now)
        )
        return true
    }

    suspend fun autoEvaluateWeightStage(pigId: Long, weightKg: Double): Long? {
        val pig = pigDao.getPigById(pigId) ?: return null
        // Preserve breeding roles (Sow=6, Boar=7, Gilt=8) from accidental overwrite
        if (pig.current_stage_id > 5L) return pig.current_stage_id
        val targetStageId = when {
            weightKg < 7.0 -> 1L  // Piglet (1.5 - 7.0 kg)
            weightKg < 25.0 -> 2L // Weaner (7.0 - 25.0 kg)
            weightKg < 60.0 -> 3L // Grower (25.0 - 60.0 kg)
            weightKg < 90.0 -> 4L // Finisher (60.0 - 90.0 kg)
            else -> 5L            // Market Ready (90.0+ kg)
        }

        if (pig.current_stage_id < targetStageId) {
            promotePig(pigId, targetStageId, null, user = "System (Weight Auto)", notes = "Auto-promoted upon reaching ${weightKg}kg")
            if (targetStageId == 5L || weightKg >= 90.0) {
                val existingAlert = alertDao.getActiveAlertForPig("Market Ready", pigId)
                if (existingAlert == null) {
                    alertDao.insertAlert(
                        AlertEntity(
                            type = "Market Ready",
                            priority = "High",
                            related_pig_id = pigId,
                            message = "Pig #${pig.tag_number} reached ${weightKg}kg (Market Ready) and is ready for sale!",
                            created_date = System.currentTimeMillis()
                        )
                    )
                }
            }
            return targetStageId
        }
        return pig.current_stage_id
    }
}

data class SwineFeedingGuideItem(
    val category: String,
    val stageName: String,
    val ageRange: String,
    val weightRange: String,
    val dailyFeedRationKg: Double,
    val dailyFeedRange: String,
    val feedType: String,
    val crudeProtein: String,
    val dailyMeals: String,
    val waterReqLiters: String,
    val managementGuide: String
)

object SwineFeedingKey {
    val table = listOf(
        SwineFeedingGuideItem(
            category = "Piglets (Suckling)",
            stageName = "Piglet",
            ageRange = "1 – 4 weeks (Day 7 to Weaning)",
            weightRange = "1.5 – 7.0 kg",
            dailyFeedRationKg = 0.3,
            dailyFeedRange = "0.2 – 0.5 kg / pig / day",
            feedType = "Creep Feed / Pre-Starter Pellets",
            crudeProtein = "20% – 22% Crude Protein",
            dailyMeals = "3–4 small fresh feeds daily",
            waterReqLiters = "0.5 – 1.0 Liters / day",
            managementGuide = "Introduce fresh creep feed in small pinches from day 7. High lactose and digestible milk proteins prepare piglet gut for weaning."
        ),
        SwineFeedingGuideItem(
            category = "Weaners",
            stageName = "Weaner",
            ageRange = "4 – 10 weeks",
            weightRange = "7.0 – 25.0 kg",
            dailyFeedRationKg = 1.0,
            dailyFeedRange = "0.8 – 1.4 kg / pig / day",
            feedType = "Weaner Starter Pellets / Mash",
            crudeProtein = "18% – 20% Crude Protein",
            dailyMeals = "Ad libitum or 3 meals daily",
            waterReqLiters = "2.0 – 4.0 Liters / day",
            managementGuide = "Transition gradually over 5 days from creep to starter. Ensure constant clean drinking water to prevent post-weaning scours."
        ),
        SwineFeedingGuideItem(
            category = "Growers",
            stageName = "Grower",
            ageRange = "10 – 16 weeks",
            weightRange = "25.0 – 60.0 kg",
            dailyFeedRationKg = 1.8,
            dailyFeedRange = "1.5 – 2.2 kg / pig / day",
            feedType = "Grower Mash / Pellets",
            crudeProtein = "16% – 18% Crude Protein",
            dailyMeals = "2 equal feeds (Morning 7am, Evening 5pm)",
            waterReqLiters = "5.0 – 7.0 Liters / day",
            managementGuide = "Maximum frame and muscle building phase. Target Average Daily Gain (ADG) 600–750g/day. Keep trough space clean."
        ),
        SwineFeedingGuideItem(
            category = "Finishers (Porkers)",
            stageName = "Finisher",
            ageRange = "16 – 24 weeks",
            weightRange = "60.0 – 90.0 kg",
            dailyFeedRationKg = 2.6,
            dailyFeedRange = "2.4 – 3.0 kg / pig / day",
            feedType = "Finisher Meal",
            crudeProtein = "14% – 16% Crude Protein",
            dailyMeals = "2 feeds daily",
            waterReqLiters = "7.0 – 10.0 Liters / day",
            managementGuide = "High energy ration to achieve market slaughter weight rapidly. Avoid excess fat buildup by adhering to ration limits."
        ),
        SwineFeedingGuideItem(
            category = "Market Ready (Heavy Baconers)",
            stageName = "Market Ready",
            ageRange = "24 – 28 weeks",
            weightRange = "90.0 – 110.0+ kg",
            dailyFeedRationKg = 3.0,
            dailyFeedRange = "2.8 – 3.2 kg / pig / day",
            feedType = "Finisher / Maintenance Mash",
            crudeProtein = "13% – 14% Crude Protein",
            dailyMeals = "2 feeds daily",
            waterReqLiters = "8.0 – 12.0 Liters / day",
            managementGuide = "Controlled feeding to maintain muscle without excessive lard thickness before slaughter."
        ),
        SwineFeedingGuideItem(
            category = "Pregnant / Gestating Sows",
            stageName = "Sow (Pregnant)",
            ageRange = "Mature (Gestation 114 days)",
            weightRange = "140.0 – 250.0 kg",
            dailyFeedRationKg = 2.2,
            dailyFeedRange = "2.0 – 2.5 kg / sow / day (2.8kg in late gestation)",
            feedType = "Sow & Weaner (Gestation Ration)",
            crudeProtein = "13% – 15% Crude Protein (High Fiber)",
            dailyMeals = "1–2 feeds daily",
            waterReqLiters = "12.0 – 18.0 Liters / day",
            managementGuide = "Do not overfeed during early-to-mid pregnancy (fat sows farrow poorly). Increase feed to 2.8kg during final 3 weeks for piglet size."
        ),
        SwineFeedingGuideItem(
            category = "Lactating Sows (Nursing)",
            stageName = "Sow (Lactating)",
            ageRange = "Nursing (Day 0 to Weaning ~28d)",
            weightRange = "150.0 – 250.0 kg",
            dailyFeedRationKg = 5.5,
            dailyFeedRange = "4.0 – 7.0 kg / sow / day",
            feedType = "Lactation Sow Feed",
            crudeProtein = "16% – 18% Crude Protein (High Calcium/Energy)",
            dailyMeals = "3 feeds daily",
            waterReqLiters = "25.0 – 40.0 Liters / day",
            managementGuide = "Golden Rule: 2.5 kg base feed + 0.5 kg for EVERY suckling piglet (e.g. 10 piglets = 7.5 kg/day). Water must never run dry!"
        ),
        SwineFeedingGuideItem(
            category = "Gilts (Breeding Prep)",
            stageName = "Gilt",
            ageRange = "24 – 32 weeks (6 – 8 months)",
            weightRange = "90.0 – 120.0 kg",
            dailyFeedRationKg = 2.4,
            dailyFeedRange = "2.2 – 2.6 kg / day (3.0kg flushing)",
            feedType = "Gilt Developer / Sow & Weaner",
            crudeProtein = "15% – 16% Crude Protein",
            dailyMeals = "2 feeds daily",
            waterReqLiters = "10.0 – 15.0 Liters / day",
            managementGuide = "Flush with 3.0 kg/day 10–14 days before servicing to increase litter ovulation rate, then drop back to 2.2 kg immediately after mating."
        ),
        SwineFeedingGuideItem(
            category = "Breeding Boars",
            stageName = "Boar",
            ageRange = "Mature (8+ months)",
            weightRange = "150.0 – 300.0 kg",
            dailyFeedRationKg = 2.5,
            dailyFeedRange = "2.2 – 2.8 kg / boar / day",
            feedType = "Boar / Breeder Mash",
            crudeProtein = "14% – 15% Crude Protein",
            dailyMeals = "2 feeds daily",
            waterReqLiters = "12.0 – 20.0 Liters / day",
            managementGuide = "Keep boars lean, muscular, and active. Overfeeding causes foot rot and lethargy during mounting. Boost feed during heavy servicing seasons."
        )
    )

    fun getRecommendation(weightKg: Double?, ageWeeks: Int?, categoryName: String?): SwineFeedingGuideItem {
        if (!categoryName.isNullOrBlank()) {
            val catLower = categoryName.lowercase()
            when {
                catLower.contains("piglet") -> return table[0]
                catLower.contains("weaner") -> return table[1]
                catLower.contains("grower") -> return table[2]
                catLower.contains("finisher") -> return table[3]
                catLower.contains("market") -> return table[4]
                catLower.contains("lactat") -> return table[6]
                catLower.contains("sow") -> return table[5]
                catLower.contains("gilt") -> return table[7]
                catLower.contains("boar") -> return table[8]
            }
        }
        if (weightKg != null && weightKg > 0) {
            return when {
                weightKg < 7.0 -> table[0]
                weightKg < 25.0 -> table[1]
                weightKg < 60.0 -> table[2]
                weightKg < 90.0 -> table[3]
                weightKg < 115.0 -> table[4]
                else -> table[5]
            }
        }
        if (ageWeeks != null && ageWeeks > 0) {
            return when {
                ageWeeks < 4 -> table[0]
                ageWeeks < 10 -> table[1]
                ageWeeks < 16 -> table[2]
                ageWeeks < 24 -> table[3]
                ageWeeks < 30 -> table[4]
                else -> table[5]
            }
        }
        return table[2] // default to Grower
    }
}

object FeedCalculator {
    data class FeedRequirement(
        val dailyKg: Double,
        val feedType: String,
        val description: String
    )

    fun getDailyRequirement(weightKg: Double, stageId: Long, sex: String = "M"): FeedRequirement {
        val categoryHint = when {
            sex.equals("F_Breeding", true) || sex.equals("Sow", true) -> "Sow"
            sex.equals("M", true) && weightKg >= 90.0 -> "Boar"
            stageId == 1L || weightKg < 7.0 -> "Piglet"
            stageId == 2L || weightKg < 25.0 -> "Weaner"
            stageId == 3L || weightKg < 60.0 -> "Grower"
            stageId == 4L || weightKg < 90.0 -> "Finisher"
            stageId == 5L -> "Market Ready"
            stageId == 6L -> "Sow"
            stageId == 7L -> "Boar"
            stageId == 8L -> "Gilt"
            else -> "Grower"
        }
        val rec = SwineFeedingKey.getRecommendation(weightKg, null, categoryHint)
        return FeedRequirement(rec.dailyFeedRationKg, rec.feedType, "${rec.crudeProtein} • ${rec.dailyMeals}")
    }
}

data class AutoFeedingCategoryPlan(
    val categoryName: String,
    val pigCount: Int,
    val rationPerPigKg: Double,
    val totalFeedKg: Double,
    val recommendedFeedType: String,
    val crudeProtein: String,
    val matchedIngredient: FeedIngredientEntity?,
    val willDeductStock: Boolean,
    val matchedMixedBatch: MixedBatchEntity? = null,
    val unitCostPerKg: Double = 0.0
)

data class AutoFeedingSummary(
    val executed: Boolean,
    val totalPigsFed: Int,
    val totalFeedKg: Double,
    val categoriesFed: Int,
    val plans: List<AutoFeedingCategoryPlan>,
    val message: String
)

data class TodayFeedingStatus(
    val isLoggedToday: Boolean,
    val totalKgLoggedToday: Double,
    val totalPigsFedToday: Int,
    val activePigsCount: Int,
    val plannedCategoriesCount: Int,
    val plannedTotalKg: Double,
    val lastLoggedTimestamp: Long?,
    val plans: List<AutoFeedingCategoryPlan> = emptyList()
)

object AutoFeedingEngine {

    private val autoFeedMutex = Mutex()

    private fun round2(v: Double): Double = Math.round(v * 100.0) / 100.0

    fun dayStartMs(timeMs: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = timeMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun dayBoundsMs(timeMs: Long): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = timeMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val end = cal.timeInMillis
        return start to end
    }

    private fun noonOfDayMs(dayMidnightMs: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = dayMidnightMs
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun isAutoLog(log: FeedingLogEntity): Boolean {
        return log.feeding_time.equals("Daily Ration", ignoreCase = true) ||
            log.notes?.contains("Automated daily ration", ignoreCase = true) == true
    }

    /**
     * Returns true for standalone mineral/vitamin/additive ingredients (e.g. Lime, Salt, Premix Booster,
     * DCP, Toxin Binder) that must NEVER be matched as a pig's entire daily kg ration on their own.
     */
    fun isMicroAdditiveIngredient(ing: FeedIngredientEntity): Boolean {
        val nl = ing.name.lowercase()
        val sc = ing.stage_category?.lowercase() ?: ""
        val isCompleteBagName = (nl.contains("finisher") || nl.contains("grower") ||
            nl.contains("weaner") || nl.contains("starter") || nl.contains("creep") ||
            nl.contains("sow") || nl.contains("porker") || nl.contains("baconer")) &&
            !nl.contains("premix") && !nl.contains("booster") && !nl.contains("binder")
        if (isCompleteBagName && (ing.bag_size_kg ?: 0.0) >= 25.0) return false
        val additiveKeywords = listOf(
            "lime", "limestone", "calcium", "dcp", "bone", "salt",
            "toxin", "binder", "booster", "vitamin", "mineral", "lysine",
            "methionine", "premix", "supplement", "concentrate"
        )
        if (additiveKeywords.any { nl.contains(it) }) return true
        // Explicit commercial bag of complete feed is allowed when >= 25kg with stage tag and non-additive name
        return ing.type == "Commercial Premix" && (ing.bag_size_kg ?: 0.0) < 25.0 && sc.isBlank()
    }

    fun matchIngredientForCategory(category: String, ingredients: List<FeedIngredientEntity>): FeedIngredientEntity? {
        val withStock = ingredients.filter { it.stock_kg > 0.01 && !isMicroAdditiveIngredient(it) }
        if (withStock.isEmpty()) return null

        // Priority 1: stage_category match
        val stageMatch = withStock.find { ing ->
            val sc = ing.stage_category?.lowercase() ?: ""
            when (category) {
                "Piglets" -> sc.contains("creep") || sc.contains("starter") || sc.contains("piglet")
                "Weaners" -> sc.contains("weaner") || sc.contains("starter")
                "Growers" -> sc.contains("grower")
                "Finishers", "Market Ready" -> sc.contains("finisher")
                "Pregnant Sows", "Lactating Sows", "Sows" -> sc.contains("sow")
                "Gilts" -> sc.contains("gilt") || sc.contains("sow")
                "Boars" -> sc.contains("boar") || sc.contains("breeder")
                else -> false
            }
        }
        if (stageMatch != null) return stageMatch

        // Priority 2: name match
        val nameMatch = withStock.find { ing ->
            val nl = ing.name.lowercase()
            when (category) {
                "Piglets" -> nl.contains("creep") || nl.contains("starter") || nl.contains("piglet")
                "Weaners" -> nl.contains("weaner") || nl.contains("starter")
                "Growers" -> nl.contains("grower")
                "Finishers", "Market Ready" -> nl.contains("finisher") || nl.contains("porker") || nl.contains("bacon")
                "Pregnant Sows", "Lactating Sows", "Sows" -> nl.contains("sow") || nl.contains("lactat") || nl.contains("gestat")
                "Gilts" -> nl.contains("gilt") || nl.contains("sow")
                "Boars" -> nl.contains("boar") || nl.contains("breeder")
                else -> false
            }
        }
        if (nameMatch != null) return nameMatch

        // Priority 3: "All Stages"
        val allStagesMatch = withStock.find { it.stage_category?.equals("All Stages", ignoreCase = true) == true }
        if (allStagesMatch != null) return allStagesMatch

        // Priority 4: Bagged complete commercial feed or highest-stock grain/feed ingredient
        return withStock.firstOrNull { it.type == "Commercial Premix" } ?: withStock.maxByOrNull { it.stock_kg }
    }

    private fun matchBatchForCategory(
        category: String,
        batches: List<MixedBatchEntity>,
        availMap: Map<Long, Double>,
        maxCreatedDayEndMs: Long? = null
    ): MixedBatchEntity? {
        val available = batches.filter {
            (availMap[it.id] ?: it.remaining_kg) > 0.01 &&
                (maxCreatedDayEndMs == null || dayStartMs(it.created_date) < maxCreatedDayEndMs)
        }
        if (available.isEmpty()) return null
        return available.find { b ->
            val bName = (b.name + " " + b.formula_name).lowercase()
            when (category) {
                "Piglets", "Weaners" -> bName.contains("weaner") || bName.contains("starter") || bName.contains("creep")
                "Growers" -> bName.contains("grower")
                "Finishers", "Market Ready" -> bName.contains("finisher") || bName.contains("porker")
                "Pregnant Sows", "Lactating Sows", "Sows", "Gilts" -> bName.contains("sow") || bName.contains("lactat") || bName.contains("gestat")
                "Boars" -> bName.contains("boar") || bName.contains("breeder")
                else -> false
            }
        } ?: available.firstOrNull()
    }

    suspend fun classifyPigCategory(
        pig: PigEntity,
        stages: List<GrowthStageEntity>,
        activePregnancies: List<PregnancyEntity>,
        farrowingRecords: List<FarrowingRecordEntity>,
        weaningRecords: List<WeaningRecordEntity>,
        now: Long = System.currentTimeMillis()
    ): String {
        val stage = stages.find { it.id == pig.current_stage_id }
        val stageName = stage?.name?.lowercase() ?: ""
        val ageWeeks = ((now - pig.birth_date) / (1000L * 60 * 60 * 24 * 7)).toInt().coerceAtLeast(0)

        // 1. Boars
        if (pig.sex.equals("M", true) && (stageName.contains("boar") || pig.current_stage_id == 7L || (ageWeeks >= 30 && pig.current_stage_id >= 4L))) {
            return "Boars"
        }

        // 2. Female pigs: Lactating Sows, Pregnant Sows, Gilts
        if (pig.sex.equals("F", true)) {
            val recentFarrowing = farrowingRecords.firstOrNull { f ->
                f.sow_id == pig.id && (now - f.farrowing_date) <= TimeUnit.DAYS.toMillis(35)
            }
            if (recentFarrowing != null) {
                val hasWeaned = weaningRecords.any { w -> w.sow_id == pig.id && w.weaning_date >= recentFarrowing.farrowing_date }
                if (!hasWeaned) {
                    return "Lactating Sows"
                }
            }

            if (activePregnancies.any { it.sow_id == pig.id }) {
                return "Pregnant Sows"
            }

            if (stageName.contains("gilt") || pig.current_stage_id == 8L || (ageWeeks in 24..32 && pig.current_stage_id !in listOf(1L, 2L, 3L))) {
                return "Gilts"
            }

            if (stageName.contains("sow") || pig.current_stage_id == 6L || ageWeeks >= 32) {
                return "Pregnant Sows"
            }
        }

        // 3. Growing stages
        if (stageName.contains("piglet") || pig.current_stage_id == 1L || ageWeeks < 4) {
            return "Piglets"
        }
        if (stageName.contains("weaner") || pig.current_stage_id == 2L || ageWeeks in 4..9) {
            return "Weaners"
        }
        if (stageName.contains("market") || pig.current_stage_id == 5L) {
            return "Market Ready"
        }
        if (stageName.contains("finisher") || pig.current_stage_id == 4L || ageWeeks in 16..24) {
            return "Finishers"
        }
        if (stageName.contains("grower") || pig.current_stage_id == 3L || ageWeeks in 10..15) {
            return "Growers"
        }

        return "Growers"
    }

    suspend fun prepareDailyFeedingPlan(
        pigDao: PigDao,
        feedDao: FeedDao,
        growthStageDao: GrowthStageDao,
        breedingDao: BreedingDao,
        mixedBatchDao: MixedBatchDao? = null,
        now: Long = System.currentTimeMillis(),
        birthDateCutoffMs: Long? = null
    ): List<AutoFeedingCategoryPlan> {
        val activePigs = pigDao.getActivePigsSync()
        if (activePigs.isEmpty()) return emptyList()

        val eligiblePigs = if (birthDateCutoffMs != null) {
            activePigs.filter { it.birth_date <= birthDateCutoffMs }.ifEmpty { activePigs }
        } else {
            activePigs
        }

        val stages = growthStageDao.getAllStagesSync()
        val activePregnancies = breedingDao.getActivePregnanciesSync()
        val farrowings = breedingDao.getAllFarrowingRecordsSync()
        val weanings = breedingDao.getAllWeaningRecordsSync()
        val ingredients = feedDao.getAllIngredientsSync()
        val mixedBatches = mixedBatchDao?.getAllMixedBatchesSync()?.filter { it.remaining_kg > 0.01 } ?: emptyList()

        // Track remaining available kg sequentially across categories so two categories don't double-count stock
        val batchAvail = mixedBatches.associate { it.id to it.remaining_kg.coerceAtLeast(0.0) }.toMutableMap()
        val ingAvail = ingredients.associate { it.id to it.stock_kg.coerceAtLeast(0.0) }.toMutableMap()

        val categoryGroups = eligiblePigs.groupBy { pig ->
            classifyPigCategory(pig, stages, activePregnancies, farrowings, weanings, now)
        }

        val plans = mutableListOf<AutoFeedingCategoryPlan>()

        val preferredOrder = listOf(
            "Piglets", "Weaners", "Growers", "Finishers", "Market Ready",
            "Pregnant Sows", "Lactating Sows", "Gilts", "Boars"
        )

        for (cat in preferredOrder) {
            val count = categoryGroups[cat]?.size ?: 0
            if (count > 0) {
                val rec = SwineFeedingKey.getRecommendation(weightKg = null, ageWeeks = null, categoryName = cat)
                val totalKg = round2(rec.dailyFeedRationKg * count)

                val matchedBatch = matchBatchForCategory(cat, mixedBatches, batchAvail)
                val currentIngList = ingredients.map { it.copy(stock_kg = ingAvail[it.id] ?: 0.0) }
                val matchedIng = if (matchedBatch == null) matchIngredientForCategory(cat, currentIngList) else null

                if (matchedBatch != null) {
                    val rem = batchAvail[matchedBatch.id] ?: 0.0
                    batchAvail[matchedBatch.id] = (rem - totalKg).coerceAtLeast(0.0)
                } else if (matchedIng != null) {
                    val rem = ingAvail[matchedIng.id] ?: 0.0
                    ingAvail[matchedIng.id] = (rem - totalKg).coerceAtLeast(0.0)
                }

                val unitCost = matchedBatch?.cost_per_kg ?: matchedIng?.cost_per_kg ?: 0.0

                plans.add(
                    AutoFeedingCategoryPlan(
                        categoryName = cat,
                        pigCount = count,
                        rationPerPigKg = rec.dailyFeedRationKg,
                        totalFeedKg = totalKg,
                        recommendedFeedType = rec.feedType,
                        crudeProtein = rec.crudeProtein,
                        matchedIngredient = matchedIng,
                        willDeductStock = (matchedBatch != null || matchedIng != null),
                        matchedMixedBatch = matchedBatch,
                        unitCostPerKg = unitCost
                    )
                )
            }
        }

        return plans
    }

    suspend fun isDailyFeedingAlreadyLoggedForDate(
        feedDao: FeedDao,
        dateMs: Long = System.currentTimeMillis()
    ): Boolean {
        val (startOfDay, endOfDay) = dayBoundsMs(dateMs)
        val dayLogs = feedDao.getFeedingLogsBetween(startOfDay, endOfDay)
        return dayLogs.any { isAutoLog(it) }
    }

    suspend fun getTodayFeedingStatus(
        feedDao: FeedDao,
        pigDao: PigDao,
        growthStageDao: GrowthStageDao,
        breedingDao: BreedingDao,
        mixedBatchDao: MixedBatchDao? = null,
        dateMs: Long = System.currentTimeMillis()
    ): TodayFeedingStatus {
        val (startOfDay, endOfDay) = dayBoundsMs(dateMs)
        val dayLogs = feedDao.getFeedingLogsBetween(startOfDay, endOfDay)
        val autoLogs = dayLogs.filter { isAutoLog(it) }
        val activePigs = pigDao.getActivePigsSync().size

        val hasManualFullHerd = dayLogs.any { it.target_scope.equals("Full Herd", ignoreCase = true) }
        val isLogged = autoLogs.isNotEmpty() || hasManualFullHerd
        val relevantLogs = when {
            autoLogs.isNotEmpty() -> autoLogs
            hasManualFullHerd -> dayLogs
            else -> emptyList()
        }
        val totalKgLogged = round2(dayLogs.sumOf { it.quantity_kg })
        // Group by category so stock-split logs on the same day don't double-count pigs
        val totalPigsFed = if (relevantLogs.isEmpty()) 0 else relevantLogs.groupBy { it.category ?: it.target_scope }.values.sumOf { catLogs ->
            catLogs.maxOf { it.num_pigs }
        }.coerceAtMost(activePigs.coerceAtLeast(1))
        val lastTimestamp = dayLogs.maxOfOrNull { it.date }

        val plans = prepareDailyFeedingPlan(pigDao, feedDao, growthStageDao, breedingDao, mixedBatchDao, dateMs)
        val plannedTotalKg = round2(plans.sumOf { it.totalFeedKg })

        return TodayFeedingStatus(
            isLoggedToday = isLogged,
            totalKgLoggedToday = totalKgLogged,
            totalPigsFedToday = totalPigsFed,
            activePigsCount = activePigs,
            plannedCategoriesCount = plans.size,
            plannedTotalKg = plannedTotalKg,
            lastLoggedTimestamp = lastTimestamp,
            plans = plans
        )
    }

    suspend fun executeDailyFeeding(
        pigDao: PigDao,
        feedDao: FeedDao,
        growthStageDao: GrowthStageDao,
        breedingDao: BreedingDao,
        alertDao: AlertDao,
        mixedBatchDao: MixedBatchDao? = null,
        currentTimeMs: Long = System.currentTimeMillis(),
        isManualTrigger: Boolean = false
    ): AutoFeedingSummary = autoFeedMutex.withLock {
        executeDailyFeedingLocked(
            pigDao = pigDao,
            feedDao = feedDao,
            growthStageDao = growthStageDao,
            breedingDao = breedingDao,
            alertDao = alertDao,
            mixedBatchDao = mixedBatchDao,
            currentTimeMs = currentTimeMs,
            isManualTrigger = isManualTrigger,
            emitAlert = true
        )
    }

    private suspend fun executeDailyFeedingLocked(
        pigDao: PigDao,
        feedDao: FeedDao,
        growthStageDao: GrowthStageDao,
        breedingDao: BreedingDao,
        alertDao: AlertDao,
        mixedBatchDao: MixedBatchDao? = null,
        currentTimeMs: Long = System.currentTimeMillis(),
        isManualTrigger: Boolean = false,
        emitAlert: Boolean = true,
        enforceBatchCreatedDate: Boolean = false
    ): AutoFeedingSummary {
        val (startOfDay, endOfDay) = dayBoundsMs(currentTimeMs)

        // ── 1. Restore stock for any existing auto-feed logs on this target day ──
        val existingLogs = feedDao.getAutoFeedingLogsForDate(startOfDay, endOfDay)
        for (old in existingLogs) {
            val restoreKg = old.deducted_kg ?: if (old.mixed_batch_id != null || old.ingredient_id != null) old.quantity_kg else 0.0
            if (restoreKg > 0.0) {
                if (old.mixed_batch_id != null) {
                    mixedBatchDao?.addStockToBatch(old.mixed_batch_id, restoreKg)
                } else if (old.ingredient_id != null) {
                    feedDao.addStock(old.ingredient_id, restoreKg)
                }
            }
        }
        feedDao.deleteAutoFeedingLogsForDate(startOfDay, endOfDay)

        // ── 2. Build plans AFTER restoration so available stock reflects restored kg ──
        val activePigs = pigDao.getActivePigsSync()
        if (activePigs.isEmpty()) {
            return AutoFeedingSummary(
                executed = false,
                totalPigsFed = 0,
                totalFeedKg = 0.0,
                categoriesFed = 0,
                plans = emptyList(),
                message = "No active pigs in herd to feed."
            )
        }

        val plans = prepareDailyFeedingPlan(
            pigDao = pigDao,
            feedDao = feedDao,
            growthStageDao = growthStageDao,
            breedingDao = breedingDao,
            mixedBatchDao = mixedBatchDao,
            now = currentTimeMs,
            birthDateCutoffMs = endOfDay
        )
        if (plans.isEmpty()) {
            return AutoFeedingSummary(
                executed = false,
                totalPigsFed = 0,
                totalFeedKg = 0.0,
                categoriesFed = 0,
                plans = emptyList(),
                message = "No active pigs in herd to feed."
            )
        }

        // ── 3. Maintain live mutable stock trackers & split safely on exhaustion ──
        val allBatches = mixedBatchDao?.getAllMixedBatchesSync() ?: emptyList()
        val batchAvail = allBatches.associate { it.id to it.remaining_kg.coerceAtLeast(0.0) }.toMutableMap()
        val allIngredients = feedDao.getAllIngredientsSync()
        val ingAvail = allIngredients.associate { it.id to it.stock_kg.coerceAtLeast(0.0) }.toMutableMap()

        val totalPigs = plans.sumOf { it.pigCount }
        val totalFeedKg = round2(plans.sumOf { it.totalFeedKg })

        for (plan in plans) {
            var remainingToLog = plan.totalFeedKg

            while (remainingToLog > 0.01) {
                val maxBatchCreatedEnd = if (enforceBatchCreatedDate) endOfDay else null
                val matchedBatch = matchBatchForCategory(plan.categoryName, allBatches, batchAvail, maxBatchCreatedEnd)
                val currentIngList = allIngredients.map { it.copy(stock_kg = ingAvail[it.id] ?: 0.0) }
                val matchedIng = if (matchedBatch == null) matchIngredientForCategory(plan.categoryName, currentIngList) else null

                if (matchedBatch != null) {
                    val avail = batchAvail[matchedBatch.id] ?: 0.0
                    val takeKg = round2(minOf(avail, remainingToLog)).coerceAtMost(avail)
                    if (takeKg <= 0.01) {
                        batchAvail[matchedBatch.id] = 0.0
                        continue
                    }

                    // Snap <= 0.01 leftover dust cleanly to 0.0
                    val deductActual = if (avail - takeKg <= 0.01) avail else takeKg
                    mixedBatchDao?.deductFromBatch(matchedBatch.id, deductActual)
                    batchAvail[matchedBatch.id] = if (avail - deductActual <= 0.01) 0.0 else (avail - deductActual)

                    val isSplit = takeKg < plan.totalFeedKg - 0.01
                    val noteSuffix = if (isSplit) " [Split batch: ${String.format(java.util.Locale.US, "%.1f", takeKg)}/${String.format(java.util.Locale.US, "%.1f", plan.totalFeedKg)} kg]" else ""

                    feedDao.insertFeedingLog(
                        FeedingLogEntity(
                            date = currentTimeMs,
                            feeding_time = "Daily Ration",
                            feed_type = matchedBatch.name,
                            quantity_kg = takeKg,
                            num_pigs = plan.pigCount,
                            target_scope = "Category",
                            category = plan.categoryName,
                            ingredient_id = null,
                            mixed_batch_id = matchedBatch.id,
                            notes = "Automated daily ration: ${plan.rationPerPigKg} kg/pig (${plan.crudeProtein})$noteSuffix",
                            cost_per_kg = matchedBatch.cost_per_kg,
                            deducted_kg = deductActual
                        )
                    )
                    remainingToLog = round2(remainingToLog - takeKg)
                } else if (matchedIng != null) {
                    val avail = ingAvail[matchedIng.id] ?: 0.0
                    val takeKg = round2(minOf(avail, remainingToLog)).coerceAtMost(avail)
                    if (takeKg <= 0.01) {
                        ingAvail[matchedIng.id] = 0.0
                        continue
                    }

                    val deductActual = if (avail - takeKg <= 0.01) avail else takeKg
                    feedDao.deductStock(matchedIng.id, deductActual)
                    val updatedAvail = if (avail - deductActual <= 0.01) 0.0 else (avail - deductActual)
                    ingAvail[matchedIng.id] = updatedAvail

                    if (updatedAvail <= matchedIng.reorder_level) {
                        val alertType = "Low Feed"
                        val msg = "${matchedIng.name} stock is LOW (${String.format("%.1f", updatedAvail)} kg remaining, reorder level: ${matchedIng.reorder_level} kg)."
                        val existing = alertDao.getActiveAlertByKeyword(alertType, matchedIng.name)
                        if (existing == null) {
                            alertDao.insertAlert(
                                AlertEntity(
                                    type = alertType,
                                    priority = "High",
                                    message = msg,
                                    created_date = currentTimeMs
                                )
                            )
                        }
                    }

                    val isSplit = takeKg < plan.totalFeedKg - 0.01
                    val noteSuffix = if (isSplit) " [Split stock: ${String.format(java.util.Locale.US, "%.1f", takeKg)}/${String.format(java.util.Locale.US, "%.1f", plan.totalFeedKg)} kg]" else ""

                    feedDao.insertFeedingLog(
                        FeedingLogEntity(
                            date = currentTimeMs,
                            feeding_time = "Daily Ration",
                            feed_type = matchedIng.name,
                            quantity_kg = takeKg,
                            num_pigs = plan.pigCount,
                            target_scope = "Category",
                            category = plan.categoryName,
                            ingredient_id = matchedIng.id,
                            mixed_batch_id = null,
                            notes = "Automated daily ration: ${plan.rationPerPigKg} kg/pig (${plan.crudeProtein})$noteSuffix",
                            cost_per_kg = matchedIng.cost_per_kg,
                            deducted_kg = takeKg
                        )
                    )
                    remainingToLog = round2(remainingToLog - takeKg)
                } else {
                    // No feed stock left to deduct — log unstocked ration cleanly with deducted_kg = 0.0
                    feedDao.insertFeedingLog(
                        FeedingLogEntity(
                            date = currentTimeMs,
                            feeding_time = "Daily Ration",
                            feed_type = plan.recommendedFeedType,
                            quantity_kg = remainingToLog,
                            num_pigs = plan.pigCount,
                            target_scope = "Category",
                            category = plan.categoryName,
                            ingredient_id = null,
                            mixed_batch_id = null,
                            notes = "Automated daily ration: ${plan.rationPerPigKg} kg/pig (No stock available in inventory)",
                            cost_per_kg = 0.0,
                            deducted_kg = 0.0
                        )
                    )
                    remainingToLog = 0.0
                }
            }
        }

        if (emitAlert) {
            val triggerType = if (isManualTrigger) "Manual 1-Tap" else "Automatic"
            alertDao.insertAlert(
                AlertEntity(
                    type = "Daily Feeding Logged",
                    priority = "Low",
                    message = "$triggerType daily feeding completed: ${String.format("%.1f", totalFeedKg)} kg fed to $totalPigs pigs across ${plans.size} categories. Stock deducted.",
                    created_date = currentTimeMs
                )
            )
        }

        return AutoFeedingSummary(
            executed = true,
            totalPigsFed = totalPigs,
            totalFeedKg = totalFeedKg,
            categoriesFed = plans.size,
            plans = plans,
            message = "Daily feeding recorded: ${String.format("%.1f", totalFeedKg)} kg for $totalPigs pigs across ${plans.size} categories."
        )
    }

    /**
     * Back-log feeding for a specific past date (e.g., missed days).
     * Deducts from active mixed batches or raw ingredients and safely replaces any existing auto-feed logs for that date.
     */
    suspend fun executeBacklogFeeding(
        pigDao: PigDao,
        feedDao: FeedDao,
        growthStageDao: GrowthStageDao,
        breedingDao: BreedingDao,
        alertDao: AlertDao,
        mixedBatchDao: MixedBatchDao? = null,
        targetDateMs: Long  // midnight of the target day
    ): AutoFeedingSummary = autoFeedMutex.withLock {
        val logTimestamp = noonOfDayMs(dayStartMs(targetDateMs))
        executeDailyFeedingLocked(
            pigDao = pigDao,
            feedDao = feedDao,
            growthStageDao = growthStageDao,
            breedingDao = breedingDao,
            alertDao = alertDao,
            mixedBatchDao = mixedBatchDao,
            currentTimeMs = logTimestamp,
            isManualTrigger = true,
            emitAlert = true
        )
    }

    /**
     * Re-runs any past Daily Ration logs that had mixed_batch_id = null and ingredient_id = null
     * and were not yet processed (deducted_kg == null or created after earliest batch),
     * so stock is accurately deducted and costs are linked without draining newer batches for older months.
     */
    suspend fun resyncUnlinkedDailyLogs(
        pigDao: PigDao,
        feedDao: FeedDao,
        growthStageDao: GrowthStageDao,
        breedingDao: BreedingDao,
        alertDao: AlertDao,
        mixedBatchDao: MixedBatchDao
    ): Int = autoFeedMutex.withLock {
        val allBatches = mixedBatchDao.getAllMixedBatchesSync()
        val earliestBatchDayStart = allBatches.filter { it.remaining_kg > 0.01 }
            .minOfOrNull { dayStartMs(it.created_date) }
        val allLogs = feedDao.getAllFeedingLogsSync()
        val unlinkedDays = allLogs
            .filter {
                isAutoLog(it) &&
                    it.mixed_batch_id == null &&
                    it.ingredient_id == null &&
                    it.deducted_kg == null &&
                    (earliestBatchDayStart == null || dayStartMs(it.date) >= earliestBatchDayStart)
            }
            .map { dayStartMs(it.date) }
            .distinct()
            .sorted() // oldest first

        var fixedCount = 0
        for (dayMidnight in unlinkedDays) {
            val summary = executeDailyFeedingLocked(
                pigDao = pigDao,
                feedDao = feedDao,
                growthStageDao = growthStageDao,
                breedingDao = breedingDao,
                alertDao = alertDao,
                mixedBatchDao = mixedBatchDao,
                currentTimeMs = noonOfDayMs(dayMidnight),
                isManualTrigger = true,
                emitAlert = false,
                enforceBatchCreatedDate = true
            )
            if (summary.executed) fixedCount++
        }
        fixedCount
    }

    /**
     * Automatically catches up any missed days between lastAutoFeedDateMs (or latest auto log) and today.
     * Prevents Android WorkManager delays / Doze from skipping days when autoFeedingEnabled is ON.
     * Respects days where the user already manually logged a Full Herd feeding so they aren't double-fed.
     * Returns today's midnight timestamp if handled.
     */
    suspend fun catchUpMissedAutoFeedings(
        pigDao: PigDao,
        feedDao: FeedDao,
        growthStageDao: GrowthStageDao,
        breedingDao: BreedingDao,
        alertDao: AlertDao,
        mixedBatchDao: MixedBatchDao,
        lastAutoFeedDateMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Long = autoFeedMutex.withLock {
        val todayMidnight = dayStartMs(nowMs)
        val activePigs = pigDao.getActivePigsSync()
        if (activePigs.isEmpty()) return@withLock todayMidnight

        val minAnchorCal = Calendar.getInstance().apply {
            timeInMillis = todayMidnight
            add(Calendar.DAY_OF_YEAR, -30)
        }
        val earliestAllowedDay = minAnchorCal.timeInMillis

        val startDay = if (lastAutoFeedDateMs > 0L) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = dayStartMs(lastAutoFeedDateMs)
                add(Calendar.DAY_OF_YEAR, 1)
            }
            maxOf(cal.timeInMillis, earliestAllowedDay)
        } else {
            val latestAutoLog = feedDao.getAllFeedingLogsSync().filter { isAutoLog(it) }.maxOfOrNull { it.date }
            if (latestAutoLog != null) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = dayStartMs(latestAutoLog)
                    add(Calendar.DAY_OF_YEAR, 1)
                }
                maxOf(cal.timeInMillis, earliestAllowedDay)
            } else {
                todayMidnight
            }
        }

        var caughtUpPastDays = 0
        var totalCatchUpKg = 0.0

        val cursor = Calendar.getInstance().apply { timeInMillis = startDay }
        while (cursor.timeInMillis <= todayMidnight) {
            val dayStart = cursor.timeInMillis
            val (_, dayEnd) = dayBoundsMs(dayStart)
            val dayLogs = feedDao.getFeedingLogsBetween(dayStart, dayEnd)
            val alreadyFedAutoOrFullHerd = dayLogs.any {
                isAutoLog(it) || it.target_scope.equals("Full Herd", ignoreCase = true)
            }
            if (!alreadyFedAutoOrFullHerd) {
                val isToday = (dayStart == todayMidnight)
                val ts = if (isToday) nowMs else noonOfDayMs(dayStart)
                val summary = executeDailyFeedingLocked(
                    pigDao = pigDao,
                    feedDao = feedDao,
                    growthStageDao = growthStageDao,
                    breedingDao = breedingDao,
                    alertDao = alertDao,
                    mixedBatchDao = mixedBatchDao,
                    currentTimeMs = ts,
                    isManualTrigger = false,
                    emitAlert = isToday,
                    enforceBatchCreatedDate = true
                )
                if (summary.executed && !isToday) {
                    caughtUpPastDays++
                    totalCatchUpKg += summary.totalFeedKg
                }
            }
            cursor.add(Calendar.DAY_OF_YEAR, 1)
        }

        if (caughtUpPastDays > 0) {
            alertDao.insertAlert(
                AlertEntity(
                    type = "Daily Feeding Logged",
                    priority = "Low",
                    message = "Auto-Feed caught up $caughtUpPastDays missed day(s) (${String.format("%.1f", totalCatchUpKg)} kg total) and deducted stock.",
                    created_date = nowMs
                )
            )
        }

        todayMidnight
    }
}



