package com.phms.app.domain.calculator

import com.phms.app.data.local.dao.*
import com.phms.app.data.local.entity.*
import com.phms.app.domain.engine.AutoFeedingEngine
import kotlin.math.abs

data class SaleEconomicsSummary(
    val totalAmount: Double,
    val totalFeedCost: Double,
    val totalMedCost: Double,
    val totalBaseCost: Double,
    val totalLifetimeInvestment: Double,
    val breakEvenPricePerKg: Double,
    val projectedProfit: Double,
    val profitMarginPct: Double
)

object FeedCalculator {
    val DEFAULT_STAGES: List<GrowthStageEntity> = listOf(
        GrowthStageEntity(id = 1, name = "Piglet", min_age_weeks = 0, max_age_weeks = 4, min_weight_kg = 1.5, max_weight_kg = 7.0, display_order = 1),
        GrowthStageEntity(id = 2, name = "Weaner", min_age_weeks = 4, max_age_weeks = 10, min_weight_kg = 7.0, max_weight_kg = 25.0, display_order = 2),
        GrowthStageEntity(id = 3, name = "Grower", min_age_weeks = 10, max_age_weeks = 16, min_weight_kg = 25.0, max_weight_kg = 60.0, display_order = 3),
        GrowthStageEntity(id = 4, name = "Finisher", min_age_weeks = 16, max_age_weeks = 24, min_weight_kg = 60.0, max_weight_kg = 90.0, display_order = 4),
        GrowthStageEntity(id = 5, name = "Market Ready", min_age_weeks = 24, max_age_weeks = 40, min_weight_kg = 90.0, max_weight_kg = 110.0, display_order = 5),
        GrowthStageEntity(id = 6, name = "Sow", min_age_weeks = 32, max_age_weeks = 200, min_weight_kg = 120.0, max_weight_kg = 250.0, display_order = 6),
        GrowthStageEntity(id = 7, name = "Boar", min_age_weeks = 32, max_age_weeks = 200, min_weight_kg = 130.0, max_weight_kg = 300.0, display_order = 7),
        GrowthStageEntity(id = 8, name = "Gilt", min_age_weeks = 24, max_age_weeks = 32, min_weight_kg = 90.0, max_weight_kg = 120.0, display_order = 8)
    )

    fun resolveStageName(stageId: Long, stages: List<GrowthStageEntity>): String? {
        return stages.find { it.id == stageId }?.name
            ?: DEFAULT_STAGES.find { it.id == stageId }?.name
    }

    fun resolveLogUnitCost(
        log: FeedingLogEntity,
        mixedBatches: List<MixedBatchEntity>,
        ingredients: List<FeedIngredientEntity>
    ): Double {
        if (log.cost_per_kg > 0.0) return log.cost_per_kg
        val mb = mixedBatches.find { it.id == log.mixed_batch_id }
        val ing = ingredients.find { it.id == log.ingredient_id }
        return mb?.cost_per_kg ?: ing?.cost_per_kg ?: 0.0
    }

    fun availableUnitCostEstimate(
        mixedBatches: List<MixedBatchEntity>,
        ingredients: List<FeedIngredientEntity>,
        fallbackPerKg: Double = 55.0
    ): Double {
        val activeBatches = mixedBatches.filter { it.remaining_kg > 0.01 && it.cost_per_kg > 0.0 }
        if (activeBatches.isNotEmpty()) {
            val totalKg = activeBatches.sumOf { it.remaining_kg }
            return if (totalKg > 0.0) activeBatches.sumOf { it.remaining_kg * it.cost_per_kg } / totalKg else activeBatches.first().cost_per_kg
        }
        val pricedBatches = mixedBatches.filter { it.cost_per_kg > 0.0 }
        if (pricedBatches.isNotEmpty()) return pricedBatches.map { it.cost_per_kg }.average()
        val completeIngs = ingredients.filter {
            it.cost_per_kg > 0.0 && !AutoFeedingEngine.isMicroAdditiveIngredient(it)
        }
        if (completeIngs.isNotEmpty()) return completeIngs.map { it.cost_per_kg }.average()
        return fallbackPerKg
    }

    /**
     * Collects all stage IDs this pig has lived through (for attributing lifetime Category feed logs).
     */
    fun stageIdsUpTo(
        currentStageId: Long,
        stageHistory: List<PigStageHistoryEntity> = emptyList()
    ): Set<Long> {
        val ids = mutableSetOf(currentStageId)
        stageHistory.filter { !it.is_reversed }.forEach {
            ids.add(it.old_stage_id)
            ids.add(it.new_stage_id)
        }
        if (currentStageId in 1L..5L) {
            for (s in 1L..currentStageId) ids.add(s)
        }
        return ids
    }

    private fun categoryMatchesStageId(
        logCategory: String,
        stageId: Long,
        stages: List<GrowthStageEntity>
    ): Boolean {
        val stageName = resolveStageName(stageId, stages) ?: return false
        return logCategory.contains(stageName, ignoreCase = true) ||
            (stageId in listOf(4L, 5L) && (
                logCategory.contains("Finisher", ignoreCase = true) ||
                logCategory.contains("Market", ignoreCase = true)
            ))
    }

    /**
     * Attributes feed weight (kg) from a single FeedingLogEntity to [pig].
     * When [lifetimeStages] is true, historical Category logs from earlier stages the pig passed
     * through (since birth_date) are included instead of dropping all prior-stage feed logs.
     */
    fun attributeFeedKgToPig(
        pig: PigEntity,
        log: FeedingLogEntity,
        stages: List<GrowthStageEntity>,
        stageHistory: List<PigStageHistoryEntity> = emptyList(),
        lifetimeStages: Boolean = true
    ): Double {
        if (log.pig_id == pig.id) return log.quantity_kg
        if (log.date < pig.birth_date) return 0.0
        if (log.pen_id != null && log.pen_id == pig.pen_id && log.num_pigs > 0) {
            return log.quantity_kg / log.num_pigs
        }
        if (log.target_scope == "Full Herd" && log.num_pigs > 0) {
            return log.quantity_kg / log.num_pigs
        }
        if (log.target_scope == "Category" && log.num_pigs > 0 && !log.category.isNullOrBlank()) {
            val eligibleStageIds = if (lifetimeStages) {
                stageIdsUpTo(pig.current_stage_id, stageHistory)
            } else {
                setOf(pig.current_stage_id)
            }
            if (eligibleStageIds.any { categoryMatchesStageId(log.category, it, stages) }) {
                return log.quantity_kg / log.num_pigs
            }
        }
        return 0.0
    }

    fun computeProjectedSaleEconomics(
        selectedPigs: List<PigEntity>,
        totalWeightKg: Double,
        pricePerKg: Double,
        feedingLogs: List<FeedingLogEntity>,
        mixedBatches: List<MixedBatchEntity>,
        ingredients: List<FeedIngredientEntity>,
        healthEvents: List<HealthEventEntity>,
        stages: List<GrowthStageEntity>,
        stageHistoryByPigId: Map<Long, List<PigStageHistoryEntity>> = emptyMap()
    ): SaleEconomicsSummary {
        val totalAmount = totalWeightKg * pricePerKg
        val directFeedCost = selectedPigs.sumOf { pig ->
            val history = stageHistoryByPigId[pig.id].orEmpty()
            feedingLogs.sumOf { log ->
                val kg = attributeFeedKgToPig(pig, log, stages, history, lifetimeStages = true)
                if (kg > 0.0) kg * resolveLogUnitCost(log, mixedBatches, ingredients) else 0.0
            }
        }
        val avgFeedCostPerKg = availableUnitCostEstimate(mixedBatches, ingredients)
        val totalFeedCost = if (directFeedCost > 0.0) directFeedCost else (totalWeightKg * 2.8 * avgFeedCostPerKg)
        val totalMedCost = selectedPigs.sumOf { pig ->
            healthEvents.filter { it.pig_id == pig.id }.sumOf { it.cost }
        }
        val totalBaseCost = selectedPigs.sumOf { pig ->
            (pig.purchase_price ?: 0.0) + (pig.transport_cost ?: 0.0)
        }
        val totalLifetimeInvestment = totalFeedCost + totalMedCost + totalBaseCost
        val breakEvenPricePerKg = if (totalWeightKg > 0.0) totalLifetimeInvestment / totalWeightKg else 0.0
        val projectedProfit = totalAmount - totalLifetimeInvestment
        val profitMarginPct = if (totalAmount > 0.0) (projectedProfit / totalAmount) * 100.0 else 0.0

        return SaleEconomicsSummary(
            totalAmount = totalAmount,
            totalFeedCost = totalFeedCost,
            totalMedCost = totalMedCost,
            totalBaseCost = totalBaseCost,
            totalLifetimeInvestment = totalLifetimeInvestment,
            breakEvenPricePerKg = breakEvenPricePerKg,
            projectedProfit = projectedProfit,
            profitMarginPct = profitMarginPct
        )
    }

    /**
     * Calculates FCR (Feed Conversion Ratio):
     * FCR = total feed consumed (kg) / total weight gain (kg)
     */
    fun calculateFCR(totalFeedConsumedKg: Double, totalWeightGainKg: Double): Double {
        if (totalWeightGainKg <= 0.0) return 0.0
        return totalFeedConsumedKg / totalWeightGainKg
    }

    /**
     * Calculates Average Daily Gain (ADG):
     * ADG = (latest_weight - previous_weight) / days_between
     */
    fun calculateADG(weightRecords: List<WeightRecordEntity>): Double {
        if (weightRecords.size < 2) return 0.0
        val sorted = weightRecords.sortedByDescending { it.date }
        val latest = sorted[0]
        val previous = sorted[1]

        val daysBetween = (latest.date - previous.date) / (1000.0 * 60 * 60 * 24)
        if (daysBetween <= 0) return 0.0

        val weightGain = latest.weight_kg - previous.weight_kg
        return weightGain / daysBetween
    }
}

data class PnLSummary(
    val totalRevenue: Double,
    val feedCost: Double,
    val healthCost: Double,
    val otherExpensesCost: Double,
    val estimatedLaborCost: Double,
    val netProfit: Double,
    val activePigCount: Int,
    val costPerPig: Double,
    val pigPurchasesCost: Double = 0.0,
    val overheadsCost: Double = 0.0,
    val buildingMaterialsCost: Double = 0.0,
    val inputMaterialsCost: Double = 0.0,
    val operationalOverheadsCost: Double = 0.0
)

object PnLCalculator {
    /**
     * Identifies historical FeedPurchaseEntity rows that were erroneously created alongside
     * `"Additive: ... added to <BatchName>"` ExpenseEntity entries when moving already-purchased
     * inventory ingredients into a MixedBatch. Filtering these out prevents double-counting, while
     * genuine external ingredient-additive purchases (`"(+...kg)"` from addAdditiveToIngredient)
     * remain included.
     */
    private fun isDuplicateAdditiveTransferPurchase(
        purchase: FeedPurchaseEntity,
        allPurchases: List<FeedPurchaseEntity>,
        allExpenses: List<ExpenseEntity>
    ): Boolean {
        if (purchase.ingredient_id <= 0L || purchase.total_cost <= 0.0) return false
        val isBatchTransferNote: (ExpenseEntity) -> Boolean = { exp ->
            val notes = exp.notes.orEmpty()
            exp.category.equals("Feed", ignoreCase = true) &&
                notes.contains("Additive:", ignoreCase = true) &&
                notes.contains(") added to ", ignoreCase = true) &&
                !notes.contains("(+")
        }
        val matchesAdditiveExpense = allExpenses.any { exp ->
            isBatchTransferNote(exp) &&
                abs(exp.date - purchase.date) <= 5_000L &&
                abs(exp.amount - purchase.total_cost) < 0.05
        }
        if (!matchesAdditiveExpense) return false
        val hasPriorPricedPurchase = allPurchases.any { other ->
            other !== purchase &&
                (other.id == 0L || other.id != purchase.id) &&
                other.ingredient_id == purchase.ingredient_id &&
                other.total_cost > 0.0 &&
                other.date <= purchase.date &&
                !allExpenses.any { exp ->
                    isBatchTransferNote(exp) &&
                        abs(exp.date - other.date) <= 5_000L &&
                        abs(exp.amount - other.total_cost) < 0.05
                }
        }
        return hasPriorPricedPurchase
    }

    private fun isHealthExpenseCategory(category: String): Boolean {
        val c = category.trim()
        return c.equals("Health", ignoreCase = true) ||
            c.equals("Health & Vet", ignoreCase = true) ||
            c.equals("Health & Meds", ignoreCase = true) ||
            c.equals("Medication", ignoreCase = true)
    }

    private fun isAutoGeneratedHealthExpense(
        expense: ExpenseEntity,
        allHealthEvents: List<HealthEventEntity>
    ): Boolean {
        val notes = expense.notes.orEmpty()
        if (notes.startsWith("Health Event (", ignoreCase = true)) return true
        return allHealthEvents.any { ev ->
            abs(ev.date - expense.date) <= 5_000L &&
                notes.contains(ev.product, ignoreCase = true) &&
                notes.contains(ev.type, ignoreCase = true)
        }
    }

    suspend fun computePnL(
        startDateMs: Long,
        feedDao: FeedDao,
        healthDao: HealthDao,
        marketDao: MarketDao,
        pigDao: PigDao,
        expenseDao: ExpenseDao? = null,
        endDateMs: Long = Long.MAX_VALUE
    ): PnLSummary {
        // Sales revenue
        val sales = marketDao.getSalesSince(startDateMs).filter { it.date <= endDateMs }
        val totalRevenue = sales.sumOf { it.total_amount }

        // Feed cost — real purchases from DB (deduplicating legacy batch additive transfers)
        val allPurchases = feedDao.getAllFeedPurchasesSync()
        val allExpenses = expenseDao?.getAllExpensesSync() ?: emptyList()

        val feedPurchases = allPurchases.filter {
            it.date in startDateMs..endDateMs &&
                !isDuplicateAdditiveTransferPurchase(it, allPurchases, allExpenses)
        }
        val feedPurchaseCost = feedPurchases.sumOf { it.total_cost }

        // Also include standalone feed expenses from expenseDao (excluding auto-generated ones to prevent double counting)
        val standaloneFeedExpenses = allExpenses
            .filter {
                it.date in startDateMs..endDateMs &&
                    it.category.equals("Feed", ignoreCase = true) &&
                    !it.notes.orEmpty().contains("Restock:", ignoreCase = true) &&
                    !it.notes.orEmpty().contains("Procurement:", ignoreCase = true) &&
                    !it.notes.orEmpty().contains("Purchase of", ignoreCase = true) &&
                    !it.notes.orEmpty().contains("Stock increase:", ignoreCase = true) &&
                    !it.notes.orEmpty().contains("Pre-mixed Batch:", ignoreCase = true) &&
                    !it.notes.orEmpty().contains("Feed Batch:", ignoreCase = true) &&
                    !it.notes.orEmpty().contains("Additive:", ignoreCase = true)
            }
            .sumOf { it.amount }

        val feedCost = feedPurchaseCost + standaloneFeedExpenses

        // Health & Medication cost — logged health events PLUS standalone manual vet/med expenses (zero double-counting)
        val healthEvents = healthDao.getAllEventsSync()
        val eventHealthCost = healthEvents
            .filter { it.date in startDateMs..endDateMs }
            .sumOf { it.cost }
        val standaloneHealthExpenses = allExpenses
            .filter {
                it.date in startDateMs..endDateMs &&
                    isHealthExpenseCategory(it.category) &&
                    !isAutoGeneratedHealthExpense(it, healthEvents)
            }
            .sumOf { it.amount }
        val healthCost = eventHealthCost + standaloneHealthExpenses

        // Pig purchases & transport expenses
        val loggedPurchaseExpenses = allExpenses
            .filter {
                it.date in startDateMs..endDateMs &&
                    (it.category.equals("Purchase", ignoreCase = true) ||
                        it.category.equals("Pig Purchase", ignoreCase = true))
            }
            .sumOf { it.amount }

        // Reconcile any purchased pig whose purchase/transport cost isn't backed by a Purchase expense row
        val allPigs = pigDao.getAllPigsSync()
        val allPurchaseRows = allExpenses.filter {
            it.category.equals("Purchase", ignoreCase = true) ||
                it.category.equals("Pig Purchase", ignoreCase = true)
        }
        val unloggedPigPurchaseCost = if (expenseDao != null) {
            allPigs.sumOf { pig ->
                val expectedCost = (pig.purchase_price ?: 0.0) + (pig.transport_cost ?: 0.0)
                if (expectedCost > 0.0 && pig.birth_date in startDateMs..endDateMs) {
                    val hasExpenseRow = allPurchaseRows.any { exp ->
                        exp.target_id.equals(pig.tag_number, ignoreCase = true) ||
                            exp.notes.orEmpty().contains("#${pig.tag_number}", ignoreCase = true)
                    }
                    if (!hasExpenseRow) expectedCost else 0.0
                } else 0.0
            }
        } else 0.0

        val pigPurchasesCost = loggedPurchaseExpenses + unloggedPigPurchaseCost

        // Other operational, building, input & equipment expenses
        val overheadExpenses = allExpenses.filter {
            it.date in startDateMs..endDateMs &&
                !it.category.equals("Feed", ignoreCase = true) &&
                !isHealthExpenseCategory(it.category) &&
                !it.category.equals("Purchase", ignoreCase = true) &&
                !it.category.equals("Pig Purchase", ignoreCase = true)
        }
        val buildingMaterialsCost = overheadExpenses
            .filter { FarmExpenseCatalog.isBuildingCategory(it.category) }
            .sumOf { it.amount }
        val inputMaterialsCost = overheadExpenses
            .filter { FarmExpenseCatalog.isInputOrEquipmentCategory(it.category) }
            .sumOf { it.amount }
        val operationalOverheadsCost = overheadExpenses
            .filter {
                !FarmExpenseCatalog.isBuildingCategory(it.category) &&
                    !FarmExpenseCatalog.isInputOrEquipmentCategory(it.category)
            }
            .sumOf { it.amount }
        val overheadsCost = buildingMaterialsCost + inputMaterialsCost + operationalOverheadsCost

        val otherExpensesCost = pigPurchasesCost + overheadsCost
        val netProfit = totalRevenue - (feedCost + healthCost + otherExpensesCost)

        val activePigs = pigDao.getActivePigsSync()
        val activeCount = activePigs.size
        val totalCosts = feedCost + healthCost + otherExpensesCost
        val costPerPig = if (activeCount > 0) totalCosts / activeCount else 0.0

        return PnLSummary(
            totalRevenue = totalRevenue,
            feedCost = feedCost,
            healthCost = healthCost,
            otherExpensesCost = otherExpensesCost,
            estimatedLaborCost = 0.0,
            netProfit = netProfit,
            activePigCount = activeCount,
            costPerPig = costPerPig,
            pigPurchasesCost = pigPurchasesCost,
            overheadsCost = overheadsCost,
            buildingMaterialsCost = buildingMaterialsCost,
            inputMaterialsCost = inputMaterialsCost,
            operationalOverheadsCost = operationalOverheadsCost
        )
    }
}
