package com.phms.app

import com.phms.app.data.local.dao.*
import com.phms.app.data.local.entity.*
import com.phms.app.domain.calculator.FeedCalculator
import com.phms.app.domain.calculator.PnLCalculator
import com.phms.app.domain.engine.AutoFeedingEngine
import com.phms.app.domain.engine.PromotionEngine
import com.phms.app.ui.screens.formatKgDisplay
import com.phms.app.ui.screens.fuzzyMatchIngredient
import com.phms.app.ui.screens.resolveLogUnitCost
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min

class FeedingCalculationsTest {

    private class FakePigDao(private val pigs: MutableList<PigEntity>) : PigDao {
        override fun getAllPigs(): Flow<List<PigEntity>> = flowOf(pigs.toList())
        override fun getActivePigs(): Flow<List<PigEntity>> = flowOf(pigs.filter { it.status == "Active" })
        override suspend fun getActivePigsSync(): List<PigEntity> = pigs.filter { it.status == "Active" }
        override suspend fun getAllPigsSync(): List<PigEntity> = pigs.toList()
        override suspend fun getPigById(id: Long): PigEntity? = pigs.find { it.id == id }
        override suspend fun getPigByTag(tagNumber: String): PigEntity? = pigs.find { it.tag_number == tagNumber }
        override suspend fun getPigsByBatchSync(batchId: Long): List<PigEntity> = pigs.filter { it.batch_id == batchId }
        override suspend fun getPigsByPenSync(penId: Long): List<PigEntity> = pigs.filter { it.pen_id == penId }
        override suspend fun getOffspringForSowSync(sowId: Long): List<PigEntity> = emptyList()
        override suspend fun getOffspringForBoarSync(boarId: Long): List<PigEntity> = emptyList()
        override suspend fun insertPig(pig: PigEntity): Long = pig.id
        override suspend fun updatePig(pig: PigEntity) {
            val idx = pigs.indexOfFirst { it.id == pig.id }
            if (idx >= 0) pigs[idx] = pig
        }
        override suspend fun updatePigStatus(pigId: Long, status: String) {}
        override suspend fun promotePig(pigId: Long, stageId: Long, newPenId: Long?) {
            val idx = pigs.indexOfFirst { it.id == pigId }
            if (idx >= 0) pigs[idx] = pigs[idx].copy(current_stage_id = stageId, pen_id = newPenId ?: pigs[idx].pen_id)
        }
        override fun getWeightsForPig(pigId: Long): Flow<List<WeightRecordEntity>> = flowOf(emptyList())
        override suspend fun getWeightsForPigSync(pigId: Long): List<WeightRecordEntity> = emptyList()
        override suspend fun getAllWeightRecordsSync(): List<WeightRecordEntity> = emptyList()
        override suspend fun insertWeightRecord(record: WeightRecordEntity): Long = 1L
        override suspend fun insertAllPigs(pigs: List<PigEntity>) {}
        override suspend fun insertAllWeightRecords(records: List<WeightRecordEntity>) {}
        override suspend fun deleteAllPigs() { pigs.clear() }
        override suspend fun deleteAllWeightRecords() {}
    }

    private class FakeGrowthStageDao(private val stages: List<GrowthStageEntity>) : GrowthStageDao {
        override fun getAllStages(): Flow<List<GrowthStageEntity>> = flowOf(stages)
        override suspend fun getAllStagesSync(): List<GrowthStageEntity> = stages
        override suspend fun getStageById(id: Long): GrowthStageEntity? = stages.find { it.id == id }
        override suspend fun insertStage(stage: GrowthStageEntity): Long = stage.id
        override suspend fun insertStages(stages: List<GrowthStageEntity>) {}
        override suspend fun updateStage(stage: GrowthStageEntity) {}
        override suspend fun deleteAllStages() {}
        override fun getStageHistoryForPig(pigId: Long): Flow<List<PigStageHistoryEntity>> = flowOf(emptyList())
        override suspend fun getAllStageHistorySync(): List<PigStageHistoryEntity> = emptyList()
        override suspend fun getStageHistoryById(id: Long): PigStageHistoryEntity? = null
        override suspend fun insertStageHistory(history: PigStageHistoryEntity): Long = 1L
        override suspend fun insertAllStageHistory(history: List<PigStageHistoryEntity>) {}
        override suspend fun updateStageHistory(history: PigStageHistoryEntity) {}
        override suspend fun deleteAllStageHistory() {}
        override fun getOccupancyForPen(penId: Long): Flow<List<PenOccupancyHistoryEntity>> = flowOf(emptyList())
        override suspend fun getAllOccupancyHistorySync(): List<PenOccupancyHistoryEntity> = emptyList()
        override suspend fun insertOccupancy(occupancy: PenOccupancyHistoryEntity): Long = 1L
        override suspend fun insertAllOccupancyHistory(records: List<PenOccupancyHistoryEntity>) {}
        override suspend fun deleteAllOccupancyHistory() {}
        override suspend fun getTargetsForStage(stageId: Long): List<GrowthTargetEntity> = emptyList()
        override suspend fun getAllGrowthTargetsSync(): List<GrowthTargetEntity> = emptyList()
        override suspend fun insertGrowthTargets(targets: List<GrowthTargetEntity>) {}
        override suspend fun deleteAllGrowthTargets() {}
    }

    private class FakeBreedingDao : BreedingDao {
        override fun getBreedingForSow(sowId: Long): Flow<List<BreedingEventEntity>> = flowOf(emptyList())
        override suspend fun getAllBreedingEventsSync(): List<BreedingEventEntity> = emptyList()
        override suspend fun insertBreedingEvent(event: BreedingEventEntity): Long = 1L
        override fun getActivePregnancies(): Flow<List<PregnancyEntity>> = flowOf(emptyList())
        override suspend fun getActivePregnanciesSync(): List<PregnancyEntity> = emptyList()
        override suspend fun getAllPregnanciesSync(): List<PregnancyEntity> = emptyList()
        override suspend fun getActivePregnancyForSow(sowId: Long): PregnancyEntity? = null
        override suspend fun insertPregnancy(pregnancy: PregnancyEntity): Long = 1L
        override suspend fun updatePregnancy(pregnancy: PregnancyEntity) {}
        override fun getFarrowingForSow(sowId: Long): Flow<List<FarrowingRecordEntity>> = flowOf(emptyList())
        override suspend fun getAllFarrowingRecordsSync(): List<FarrowingRecordEntity> = emptyList()
        override suspend fun insertFarrowingRecord(record: FarrowingRecordEntity): Long = 1L
        override fun getWeaningForSow(sowId: Long): Flow<List<WeaningRecordEntity>> = flowOf(emptyList())
        override suspend fun getAllWeaningRecordsSync(): List<WeaningRecordEntity> = emptyList()
        override suspend fun insertWeaningRecord(record: WeaningRecordEntity): Long = 1L
        override fun getAllGiltHeatRecords(): Flow<List<GiltHeatRecordEntity>> = flowOf(emptyList())
        override suspend fun getAllGiltHeatRecordsSync(): List<GiltHeatRecordEntity> = emptyList()
        override suspend fun insertGiltHeatRecord(record: GiltHeatRecordEntity): Long = 1L
        override suspend fun updateGiltHeatStatus(id: Long, status: String) {}
        override suspend fun insertAllBreedingEvents(events: List<BreedingEventEntity>) {}
        override suspend fun insertAllPregnancies(pregnancies: List<PregnancyEntity>) {}
        override suspend fun insertAllFarrowingRecords(records: List<FarrowingRecordEntity>) {}
        override suspend fun insertAllWeaningRecords(records: List<WeaningRecordEntity>) {}
        override suspend fun insertAllGiltHeatRecords(records: List<GiltHeatRecordEntity>) {}
        override suspend fun deleteAllBreedingEvents() {}
        override suspend fun deleteAllPregnancies() {}
        override suspend fun deleteAllFarrowingRecords() {}
        override suspend fun deleteAllWeaningRecords() {}
        override suspend fun deleteAllGiltHeatRecords() {}
    }

    private class FakeAlertDao : AlertDao {
        val alerts = mutableListOf<AlertEntity>()
        private var seq = 1L
        override fun getActiveAlerts(now: Long): Flow<List<AlertEntity>> = flowOf(alerts)
        override fun getCriticalAlerts(now: Long): Flow<List<AlertEntity>> = flowOf(emptyList())
        override fun getAllAlerts(): Flow<List<AlertEntity>> = flowOf(alerts)
        override suspend fun getAllAlertsSync(): List<AlertEntity> = alerts
        override suspend fun getActiveAlertsSync(now: Long): List<AlertEntity> = alerts
        override suspend fun getActiveAlertForPig(type: String, pigId: Long): AlertEntity? = null
        override suspend fun getActiveAlertByTypeAndMessage(type: String, message: String): AlertEntity? = null
        override suspend fun getActiveAlertByKeyword(type: String, keyword: String): AlertEntity? =
            alerts.firstOrNull { it.type == type && it.message.contains(keyword) && it.status == "Active" }
        override suspend fun insertAlert(alert: AlertEntity): Long {
            val id = seq++
            alerts.add(alert.copy(id = id))
            return id
        }
        override suspend fun insertAllAlerts(alerts: List<AlertEntity>) {}
        override suspend fun markAlertDone(alertId: Long) {}
        override suspend fun snoozeAlert(alertId: Long, snoozedUntil: Long) {}
        override suspend fun deleteAlertsByType(type: String) {}
        override suspend fun deleteAllAlerts() { alerts.clear() }
    }

    private class FakeFeedDao(
        val ingredients: MutableList<FeedIngredientEntity> = mutableListOf(),
        val logs: MutableList<FeedingLogEntity> = mutableListOf(),
        val purchases: MutableList<FeedPurchaseEntity> = mutableListOf()
    ) : FeedDao {
        private var logSeq = 1L
        override fun getAllIngredients(): Flow<List<FeedIngredientEntity>> = flowOf(ingredients)
        override suspend fun getAllIngredientsSync(): List<FeedIngredientEntity> = ingredients.toList()
        override suspend fun getIngredientById(id: Long): FeedIngredientEntity? = ingredients.find { it.id == id }
        override suspend fun insertIngredient(ingredient: FeedIngredientEntity): Long {
            ingredients.add(ingredient)
            return ingredient.id
        }
        override suspend fun updateIngredient(ingredient: FeedIngredientEntity) {
            val idx = ingredients.indexOfFirst { it.id == ingredient.id }
            if (idx >= 0) ingredients[idx] = ingredient
        }
        override suspend fun addStock(ingredientId: Long, addedKg: Double) {
            val idx = ingredients.indexOfFirst { it.id == ingredientId }
            if (idx >= 0) ingredients[idx] = ingredients[idx].copy(stock_kg = ingredients[idx].stock_kg + addedKg)
        }
        override suspend fun deductStock(ingredientId: Long, deductedKg: Double) {
            val idx = ingredients.indexOfFirst { it.id == ingredientId }
            if (idx >= 0) ingredients[idx] = ingredients[idx].copy(stock_kg = max(0.0, ingredients[idx].stock_kg - deductedKg))
        }
        override fun getAllFormulas(): Flow<List<FeedFormulaEntity>> = flowOf(emptyList())
        override suspend fun getAllFormulasSync(): List<FeedFormulaEntity> = emptyList()
        override suspend fun insertFormula(formula: FeedFormulaEntity): Long = 1L
        override suspend fun insertAllFormulas(formulas: List<FeedFormulaEntity>) {}
        override suspend fun deleteAllFormulas() {}
        override fun getAllFeedingLogs(): Flow<List<FeedingLogEntity>> = flowOf(logs)
        override suspend fun getAllFeedingLogsSync(): List<FeedingLogEntity> = logs.toList()
        override suspend fun getFeedingLogsSince(startDate: Long): List<FeedingLogEntity> = logs.filter { it.date >= startDate }
        override suspend fun getFeedingLogsBetween(startOfDayMs: Long, endOfDayMs: Long): List<FeedingLogEntity> =
            logs.filter { it.date >= startOfDayMs && it.date < endOfDayMs }
        override suspend fun insertFeedingLog(log: FeedingLogEntity): Long {
            val id = logSeq++
            logs.add(log.copy(id = id))
            return id
        }
        override fun getAllPurchases(): Flow<List<FeedPurchaseEntity>> = flowOf(purchases)
        override suspend fun getAllFeedPurchasesSync(): List<FeedPurchaseEntity> = purchases.toList()
        override suspend fun getPurchasesSince(startDate: Long): List<FeedPurchaseEntity> = purchases.filter { it.date >= startDate }
        override suspend fun insertPurchase(purchase: FeedPurchaseEntity): Long {
            purchases.add(purchase)
            return purchases.size.toLong()
        }
        override suspend fun insertAllIngredients(ingredients: List<FeedIngredientEntity>) {}
        override suspend fun insertAllFeedingLogs(logs: List<FeedingLogEntity>) {}
        override suspend fun insertAllFeedPurchases(purchases: List<FeedPurchaseEntity>) {}
        override suspend fun deleteIngredientById(id: Long) {}
        override suspend fun deleteAllIngredients() { ingredients.clear() }
        override suspend fun deleteAllFeedingLogs() { logs.clear() }
        override suspend fun deleteAutoFeedingLogsForDate(startOfDayMs: Long, endOfDayMs: Long) {
            logs.removeAll { it.date >= startOfDayMs && it.date < endOfDayMs && it.feeding_time == "Daily Ration" }
        }
        override suspend fun deleteFeedingLogById(logId: Long) {
            logs.removeAll { it.id == logId }
        }
        override suspend fun getFeedingLogById(id: Long): FeedingLogEntity? = logs.find { it.id == id }
        override suspend fun getAutoFeedingLogsForDate(startOfDayMs: Long, endOfDayMs: Long): List<FeedingLogEntity> =
            logs.filter { it.date >= startOfDayMs && it.date < endOfDayMs && it.feeding_time == "Daily Ration" }
        override suspend fun deleteAllFeedPurchases() {}
    }

    private class FakeMixedBatchDao(val batches: MutableList<MixedBatchEntity>) : MixedBatchDao {
        override fun getAllMixedBatches(): Flow<List<MixedBatchEntity>> = flowOf(batches)
        override fun getAvailableMixedBatches(): Flow<List<MixedBatchEntity>> = flowOf(batches.filter { it.remaining_kg > 0 })
        override suspend fun getAllMixedBatchesSync(): List<MixedBatchEntity> = batches.toList()
        override suspend fun getMixedBatchById(batchId: Long): MixedBatchEntity? = batches.find { it.id == batchId }
        override suspend fun insertMixedBatch(batch: MixedBatchEntity): Long {
            batches.add(batch)
            return batch.id
        }
        override suspend fun insertAllMixedBatches(batches: List<MixedBatchEntity>) {
            this.batches.addAll(batches)
        }
        override suspend fun updateMixedBatch(batch: MixedBatchEntity) {
            val idx = batches.indexOfFirst { it.id == batch.id }
            if (idx >= 0) batches[idx] = batch
        }
        override suspend fun deductFromBatch(batchId: Long, usedKg: Double) {
            val idx = batches.indexOfFirst { it.id == batchId }
            if (idx >= 0) batches[idx] = batches[idx].copy(remaining_kg = max(0.0, batches[idx].remaining_kg - usedKg))
        }
        override suspend fun addStockToBatch(batchId: Long, addedKg: Double) {
            val idx = batches.indexOfFirst { it.id == batchId }
            if (idx >= 0) batches[idx] = batches[idx].copy(remaining_kg = min(batches[idx].total_kg, batches[idx].remaining_kg + addedKg))
        }
        override suspend fun deleteMixedBatch(batchId: Long) { batches.removeAll { it.id == batchId } }
        override suspend fun deleteAllMixedBatches() { batches.clear() }
    }

    private fun dayMidnight(daysAgo: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -daysAgo)
        }.timeInMillis
    }

    @Test
    fun backlogFeeding_deductsFromMixedBatchAndSetsUnitCost() = runBlocking {
        // 1 Grower (1.8 kg/day), 5 missed days => 9.0 kg total from a 16.0 kg batch => 7.0 kg left
        val birth = dayMidnight(100) // ~14 weeks old
        val pigDao = FakePigDao(mutableListOf(PigEntity(id = 1, tag_number = "G1", breed = "Large White", sex = "M", birth_date = birth, source = "Born", pen_id = 1, batch_id = null, current_stage_id = 3)))
        val stageDao = FakeGrowthStageDao(listOf(GrowthStageEntity(id = 3, name = "Grower", min_age_weeks = 10, max_age_weeks = 16, min_weight_kg = 25.0, max_weight_kg = 60.0, display_order = 3)))
        val feedDao = FakeFeedDao()
        val batchDao = FakeMixedBatchDao(mutableListOf(
            MixedBatchEntity(id = 10, name = "Grower Mix", formula_name = "Grower", total_kg = 81.0, remaining_kg = 16.0, cost_per_kg = 55.5, total_cost = 4495.5, ingredients_used_json = "[]", created_date = dayMidnight(20))
        ))
        val breedingDao = FakeBreedingDao()
        val alertDao = FakeAlertDao()

        for (d in 5 downTo 1) {
            AutoFeedingEngine.executeBacklogFeeding(
                pigDao = pigDao,
                feedDao = feedDao,
                growthStageDao = stageDao,
                breedingDao = breedingDao,
                alertDao = alertDao,
                mixedBatchDao = batchDao,
                targetDateMs = dayMidnight(d)
            )
        }

        val remaining = batchDao.getMixedBatchById(10)!!.remaining_kg
        assertEquals(7.0, remaining, 0.01)
        assertEquals(5, feedDao.logs.size)
        feedDao.logs.forEach { log ->
            assertEquals(10L, log.mixed_batch_id)
            assertEquals(1.8, log.quantity_kg, 0.01)
            assertEquals(1.8, log.deducted_kg!!, 0.01)
            assertEquals(55.5, log.cost_per_kg, 0.001)
            val cost = log.quantity_kg * resolveLogUnitCost(log, batchDao.batches, feedDao.ingredients)
            assertEquals(99.9, cost, 0.01)
        }
    }

    @Test
    fun partialBatchExhaustion_splitsCleanlyWithoutPhantomStockOnOverride() = runBlocking {
        // 2 Growers => 3.6 kg/day total. Batch #1 has only 2.0 kg, Batch #2 has 10.0 kg.
        val birth = dayMidnight(100)
        val pigDao = FakePigDao(mutableListOf(
            PigEntity(id = 1, tag_number = "G1", breed = "LW", sex = "M", birth_date = birth, source = "Born", pen_id = 1, batch_id = null, current_stage_id = 3),
            PigEntity(id = 2, tag_number = "G2", breed = "LW", sex = "M", birth_date = birth, source = "Born", pen_id = 1, batch_id = null, current_stage_id = 3)
        ))
        val stageDao = FakeGrowthStageDao(listOf(GrowthStageEntity(id = 3, name = "Grower", min_age_weeks = 10, max_age_weeks = 16, min_weight_kg = 25.0, max_weight_kg = 60.0, display_order = 3)))
        val feedDao = FakeFeedDao()
        val batchDao = FakeMixedBatchDao(mutableListOf(
            MixedBatchEntity(id = 1, name = "Batch Old", formula_name = "Grower", total_kg = 50.0, remaining_kg = 2.0, cost_per_kg = 50.0, total_cost = 2500.0, ingredients_used_json = "[]", created_date = dayMidnight(10)),
            MixedBatchEntity(id = 2, name = "Batch New", formula_name = "Grower", total_kg = 50.0, remaining_kg = 10.0, cost_per_kg = 60.0, total_cost = 3000.0, ingredients_used_json = "[]", created_date = dayMidnight(1))
        ))
        val breedingDao = FakeBreedingDao()
        val alertDao = FakeAlertDao()

        val todayNoon = dayMidnight(0) + 12 * 3600000L
        AutoFeedingEngine.executeDailyFeeding(pigDao, feedDao, stageDao, breedingDao, alertDao, batchDao, todayNoon, true)

        assertEquals(0.0, batchDao.getMixedBatchById(1)!!.remaining_kg, 0.01)
        assertEquals(8.4, batchDao.getMixedBatchById(2)!!.remaining_kg, 0.01)
        assertEquals(2, feedDao.logs.size)
        assertEquals(2.0, feedDao.logs.first { it.mixed_batch_id == 1L }.deducted_kg!!, 0.01)
        assertEquals(1.6, feedDao.logs.first { it.mixed_batch_id == 2L }.deducted_kg!!, 0.01)

        // Status should count 2 pigs fed (not 4 from split!) and 3.6 kg total
        val status = AutoFeedingEngine.getTodayFeedingStatus(feedDao, pigDao, stageDao, breedingDao, batchDao, todayNoon)
        assertEquals(2, status.totalPigsFedToday)
        assertEquals(3.6, status.totalKgLoggedToday, 0.01)

        // Re-running same day restores exact 2.0 to Batch 1 and 1.6 to Batch 2, then deducts identically
        AutoFeedingEngine.executeDailyFeeding(pigDao, feedDao, stageDao, breedingDao, alertDao, batchDao, todayNoon, true)
        assertEquals(0.0, batchDao.getMixedBatchById(1)!!.remaining_kg, 0.01)
        assertEquals(8.4, batchDao.getMixedBatchById(2)!!.remaining_kg, 0.01)
    }

    @Test
    fun pastDayLoggedCheck_isBoundedToTargetDayAndCatchUpFillsMissedDays() = runBlocking {
        val birth = dayMidnight(100)
        val pigDao = FakePigDao(mutableListOf(PigEntity(id = 1, tag_number = "G1", breed = "LW", sex = "M", birth_date = birth, source = "Born", pen_id = 1, batch_id = null, current_stage_id = 3)))
        val stageDao = FakeGrowthStageDao(listOf(GrowthStageEntity(id = 3, name = "Grower", min_age_weeks = 10, max_age_weeks = 16, min_weight_kg = 25.0, max_weight_kg = 60.0, display_order = 3)))
        val feedDao = FakeFeedDao()
        val batchDao = FakeMixedBatchDao(mutableListOf(
            MixedBatchEntity(id = 1, name = "Grower Mix", formula_name = "Grower", total_kg = 100.0, remaining_kg = 20.0, cost_per_kg = 50.0, total_cost = 5000.0, ingredients_used_json = "[]", created_date = dayMidnight(10))
        ))
        val breedingDao = FakeBreedingDao()
        val alertDao = FakeAlertDao()

        // Suppose day -4 was logged, days -3, -2, -1, 0 were skipped by WorkManager
        feedDao.insertFeedingLog(FeedingLogEntity(date = dayMidnight(4) + 12 * 3600000L, feeding_time = "Daily Ration", quantity_kg = 1.8, num_pigs = 1, mixed_batch_id = 1L, cost_per_kg = 50.0, deducted_kg = 1.8))

        // Catch up from lastAutoFeedDateMs = day -4
        val handledDay = AutoFeedingEngine.catchUpMissedAutoFeedings(
            pigDao = pigDao,
            feedDao = feedDao,
            growthStageDao = stageDao,
            breedingDao = breedingDao,
            alertDao = alertDao,
            mixedBatchDao = batchDao,
            lastAutoFeedDateMs = dayMidnight(4),
            nowMs = dayMidnight(0) + 9 * 3600000L
        )

        assertEquals(dayMidnight(0), handledDay)
        // Days -3, -2, -1, 0 => 4 days * 1.8 = 7.2 kg deducted => 20.0 - 7.2 = 12.8 kg left
        assertEquals(12.8, batchDao.getMixedBatchById(1)!!.remaining_kg, 0.01)
        assertEquals(5, feedDao.logs.size)
        // Checking day -1 should be true, day -5 should be false (bounded, not leaked by day 0 log!)
        assertTrue(AutoFeedingEngine.isDailyFeedingAlreadyLoggedForDate(feedDao, dayMidnight(1)))
        assertFalse(AutoFeedingEngine.isDailyFeedingAlreadyLoggedForDate(feedDao, dayMidnight(5)))
    }

    @Test
    fun formatKgDisplay_preservesQuarterAndHalfKilosAccurately() {
        assertEquals("2 kg", formatKgDisplay(2.0))
        assertEquals("1.8 kg", formatKgDisplay(1.8))
        assertEquals("0.25 kg", formatKgDisplay(0.25))
        assertEquals("5.4 kg", formatKgDisplay(5.3999999999999995))
    }

    @Test
    fun matchIngredientForCategory_excludesMicroAdditivesAndAllowsCompleteCommercialBags() {
        val lime = FeedIngredientEntity(
            id = 1L, name = "Lime", stock_kg = 15.0, cost_per_kg = 15.0,
            reorder_level = 2.0, type = "Raw Ingredient"
        )
        val premixBooster = FeedIngredientEntity(
            id = 2L, name = "Premix Booster", stock_kg = 10.0, cost_per_kg = 200.0,
            reorder_level = 1.0, type = "Commercial Premix"
        )
        val toxinBinder = FeedIngredientEntity(
            id = 3L, name = "Toxin Binder", stock_kg = 8.0, cost_per_kg = 450.0,
            reorder_level = 1.0, type = "Additive"
        )
        val completeGrower = FeedIngredientEntity(
            id = 4L, name = "Grower Mash Pellets", stock_kg = 50.0, cost_per_kg = 65.0,
            reorder_level = 10.0, type = "Commercial Premix", stage_category = "Grower"
        )

        assertTrue(AutoFeedingEngine.isMicroAdditiveIngredient(lime))
        assertTrue(AutoFeedingEngine.isMicroAdditiveIngredient(premixBooster))
        assertTrue(AutoFeedingEngine.isMicroAdditiveIngredient(toxinBinder))
        assertFalse(AutoFeedingEngine.isMicroAdditiveIngredient(completeGrower))

        // Only micro-additives in stock -> must NOT feed 5.4 kg of Premix Booster or Lime
        assertNull(AutoFeedingEngine.matchIngredientForCategory("Growers", listOf(lime, premixBooster, toxinBinder)))

        // With complete commercial bag available -> selects the complete Grower Mash Pellets
        val chosen = AutoFeedingEngine.matchIngredientForCategory("Growers", listOf(lime, premixBooster, completeGrower))
        assertNotNull(chosen)
        assertEquals(4L, chosen!!.id)
    }

    @Test
    fun resyncUnlinkedDailyLogs_skipsNoStockRowsAndRespectsBatchCreatedDate() = runBlocking {
        val birth = dayMidnight(100)
        val pigDao = FakePigDao(mutableListOf(
            PigEntity(id = 1, tag_number = "G1", breed = "LW", sex = "M", birth_date = birth, source = "Born", pen_id = 1, batch_id = null, current_stage_id = 3)
        ))
        val stageDao = FakeGrowthStageDao(listOf(
            GrowthStageEntity(id = 3, name = "Grower", min_age_weeks = 10, max_age_weeks = 16, min_weight_kg = 25.0, max_weight_kg = 60.0, display_order = 3)
        ))
        val feedDao = FakeFeedDao()
        val batchDao = FakeMixedBatchDao(mutableListOf(
            MixedBatchEntity(
                id = 6L, name = "Farm Formulated Mix", formula_name = "Grower",
                total_kg = 39.0, remaining_kg = 20.0, cost_per_kg = 54.8, total_cost = 2137.2,
                ingredients_used_json = "[]", created_date = dayMidnight(10)
            )
        ))
        val breedingDao = FakeBreedingDao()
        val alertDao = FakeAlertDao()

        // 1) Explicit deducted_kg = 0.0 row ("No stock available") from 2 days ago -> must be skipped
        feedDao.insertFeedingLog(FeedingLogEntity(
            date = dayMidnight(2) + 8 * 3600000L, feeding_time = "Daily Ration",
            quantity_kg = 1.8, num_pigs = 1, category = "Growers",
            mixed_batch_id = null, ingredient_id = null, deducted_kg = 0.0
        ))
        // 2) Legacy unlinked row (deducted_kg = null) from 15 days ago (BEFORE batch created_date = day -10) -> must NOT drain batch #6
        feedDao.insertFeedingLog(FeedingLogEntity(
            date = dayMidnight(15) + 8 * 3600000L, feeding_time = "Daily Ration",
            quantity_kg = 1.8, num_pigs = 1, category = "Growers",
            mixed_batch_id = null, ingredient_id = null, deducted_kg = null
        ))
        // 3) Legacy unlinked row (deducted_kg = null) from 5 days ago (AFTER batch created_date = day -10) -> MUST link & deduct
        feedDao.insertFeedingLog(FeedingLogEntity(
            date = dayMidnight(5) + 8 * 3600000L, feeding_time = "Daily Ration",
            quantity_kg = 1.8, num_pigs = 1, category = "Growers",
            mixed_batch_id = null, ingredient_id = null, deducted_kg = null
        ))

        val resynced = AutoFeedingEngine.resyncUnlinkedDailyLogs(pigDao, feedDao, stageDao, breedingDao, alertDao, batchDao)
        assertEquals(1, resynced)
        assertEquals(18.2, batchDao.getMixedBatchById(6L)!!.remaining_kg, 0.01)
    }

    @Test
    fun catchUpMissedAutoFeedings_doesNotDoubleLogDayWithManualFullHerdFeeding() = runBlocking {
        val birth = dayMidnight(100)
        val pigDao = FakePigDao(mutableListOf(
            PigEntity(id = 1, tag_number = "G1", breed = "LW", sex = "M", birth_date = birth, source = "Born", pen_id = 1, batch_id = null, current_stage_id = 3)
        ))
        val stageDao = FakeGrowthStageDao(listOf(
            GrowthStageEntity(id = 3, name = "Grower", min_age_weeks = 10, max_age_weeks = 16, min_weight_kg = 25.0, max_weight_kg = 60.0, display_order = 3)
        ))
        val feedDao = FakeFeedDao()
        val batchDao = FakeMixedBatchDao(mutableListOf(
            MixedBatchEntity(
                id = 1L, name = "Grower Mix", formula_name = "Grower",
                total_kg = 50.0, remaining_kg = 20.0, cost_per_kg = 54.8, total_cost = 2740.0,
                ingredients_used_json = "[]", created_date = dayMidnight(10)
            )
        ))
        val breedingDao = FakeBreedingDao()
        val alertDao = FakeAlertDao()

        // Day -2 had a manual Full Herd feeding at 07:00 AM; Day -1 and Day 0 had nothing
        feedDao.insertFeedingLog(FeedingLogEntity(
            date = dayMidnight(2) + 7 * 3600000L, feeding_time = "Morning",
            quantity_kg = 2.0, num_pigs = 1, target_scope = "Full Herd",
            mixed_batch_id = 1L, cost_per_kg = 54.8, deducted_kg = 2.0
        ))

        AutoFeedingEngine.catchUpMissedAutoFeedings(
            pigDao = pigDao,
            feedDao = feedDao,
            growthStageDao = stageDao,
            breedingDao = breedingDao,
            alertDao = alertDao,
            mixedBatchDao = batchDao,
            lastAutoFeedDateMs = dayMidnight(3),
            nowMs = dayMidnight(0) + 9 * 3600000L
        )

        // Should have 1 manual log on Day -2 + 2 auto logs (Day -1, Day 0) = 3 logs total (no double-log on Day -2)
        assertEquals(3, feedDao.logs.size)
        // Batch started at 20.0; only Day -1 (1.8 kg) and Day 0 (1.8 kg) were newly auto-deducted => 16.4 kg
        assertEquals(16.4, batchDao.getMixedBatchById(1L)!!.remaining_kg, 0.01)
    }

    private class FakeHealthDao(val events: MutableList<HealthEventEntity> = mutableListOf()) : HealthDao {
        override fun getEventsForPig(pigId: Long): Flow<List<HealthEventEntity>> = flowOf(events.filter { it.pig_id == pigId })
        override fun getAllEvents(): Flow<List<HealthEventEntity>> = flowOf(events)
        override suspend fun getAllEventsSync(): List<HealthEventEntity> = events.toList()
        override suspend fun getEventsForPigSync(pigId: Long): List<HealthEventEntity> = events.filter { it.pig_id == pigId }
        override suspend fun getEventsWithWithdrawal(): List<HealthEventEntity> = events.filter { it.withdrawal_days > 0 }
        override suspend fun insertHealthEvent(event: HealthEventEntity): Long { events.add(event); return events.size.toLong() }
        override suspend fun insertAllHealthEvents(events: List<HealthEventEntity>) { this.events.addAll(events) }
        override suspend fun deleteAllHealthEvents() { events.clear() }
        override fun getAllSymptoms(): Flow<List<SymptomEntity>> = flowOf(emptyList())
        override suspend fun getAllSymptomsSync(): List<SymptomEntity> = emptyList()
        override suspend fun getSymptomsSince(startDate: Long): List<SymptomEntity> = emptyList()
        override suspend fun insertSymptom(symptom: SymptomEntity): Long = 1L
        override suspend fun insertAllSymptoms(symptoms: List<SymptomEntity>) {}
        override suspend fun deleteAllSymptoms() {}
        override fun getActiveQuarantines(): Flow<List<QuarantineEntity>> = flowOf(emptyList())
        override suspend fun getAllQuarantinesSync(): List<QuarantineEntity> = emptyList()
        override suspend fun getActiveQuarantineForPig(pigId: Long): QuarantineEntity? = null
        override suspend fun insertQuarantine(quarantine: QuarantineEntity): Long = 1L
        override suspend fun insertAllQuarantines(quarantines: List<QuarantineEntity>) {}
        override suspend fun clearQuarantine(quarantineId: Long) {}
        override suspend fun deleteAllQuarantines() {}
    }

    private class FakeMarketDao(val sales: MutableList<SaleEntity> = mutableListOf()) : MarketDao {
        override fun getAllBuyers(): Flow<List<BuyerEntity>> = flowOf(emptyList())
        override suspend fun getAllBuyersSync(): List<BuyerEntity> = emptyList()
        override suspend fun insertBuyer(buyer: BuyerEntity): Long = 1L
        override suspend fun insertAllBuyers(buyers: List<BuyerEntity>) {}
        override suspend fun updateBuyer(buyer: BuyerEntity) {}
        override suspend fun deleteBuyer(buyer: BuyerEntity) {}
        override suspend fun deleteBuyerById(id: Long) {}
        override suspend fun deleteCommunityBuyers() {}
        override fun getAllSales(): Flow<List<SaleEntity>> = flowOf(sales)
        override suspend fun getAllSalesSync(): List<SaleEntity> = sales.toList()
        override suspend fun getSalesSince(startDate: Long): List<SaleEntity> = sales.filter { it.date >= startDate }
        override suspend fun insertSale(sale: SaleEntity): Long { sales.add(sale); return sales.size.toLong() }
        override suspend fun insertAllSales(sales: List<SaleEntity>) { this.sales.addAll(sales) }
        override suspend fun deleteAllBuyers() {}
        override suspend fun deleteAllSales() { sales.clear() }
    }

    private class FakeExpenseDao(val expenses: MutableList<ExpenseEntity> = mutableListOf()) : ExpenseDao {
        override fun getAllExpenses(): Flow<List<ExpenseEntity>> = flowOf(expenses)
        override suspend fun getAllExpensesSync(): List<ExpenseEntity> = expenses.toList()
        override suspend fun getExpensesSince(startDate: Long): List<ExpenseEntity> = expenses.filter { it.date >= startDate }
        override suspend fun insertExpense(expense: ExpenseEntity): Long { expenses.add(expense); return expenses.size.toLong() }
        override suspend fun insertAllExpenses(expenses: List<ExpenseEntity>) { this.expenses.addAll(expenses) }
        override suspend fun updateExpense(expense: ExpenseEntity) {
            val idx = expenses.indexOfFirst { it.id == expense.id }
            if (idx >= 0) expenses[idx] = expense
        }
        override suspend fun deleteExpenseById(expenseId: Long) {
            expenses.removeAll { it.id == expenseId }
        }
        override suspend fun deleteFeedExpenses() { expenses.removeAll { it.category.equals("Feed", ignoreCase = true) } }
        override suspend fun deleteAllExpenses() { expenses.clear() }
    }

    @Test
    fun pnlCalculator_avoidsHealthAndFeedDoubleCountingAndIncludesOtherOverheads() = runBlocking {
        val now = dayMidnight(0) + 12 * 3600000L
        val pigDao = FakePigDao(mutableListOf(
            PigEntity(id = 1, tag_number = "P1", breed = "LW", sex = "M", birth_date = dayMidnight(90), source = "Born", pen_id = 1, batch_id = null, current_stage_id = 3),
            PigEntity(id = 2, tag_number = "P2", breed = "LW", sex = "F", birth_date = dayMidnight(90), source = "Born", pen_id = 1, batch_id = null, current_stage_id = 3)
        ))
        val feedDao = FakeFeedDao(
            purchases = mutableListOf(
                FeedPurchaseEntity(id = 1, ingredient_id = 1, date = now, quantity_kg = 80.0, total_cost = 4000.0)
            )
        )
        val healthDao = FakeHealthDao(
            mutableListOf(
                HealthEventEntity(id = 1, pig_id = 1, date = now, type = "Treatment", product = "Oxy", dosage = "2ml", route = "Inj", cost = 600.0)
            )
        )
        val marketDao = FakeMarketDao(
            mutableListOf(
                SaleEntity(id = 1, buyer_id = 1, date = now, pig_ids_json = "[9]", total_weight = 80.0, price_per_kg = 250.0, total_amount = 20000.0, payment_status = "Paid")
            )
        )
        val expenseDao = FakeExpenseDao(
            mutableListOf(
                ExpenseEntity(id = 1, category = "Feed", amount = 4000.0, date = now, notes = "Procurement: Maize 80kg"),
                ExpenseEntity(id = 2, category = "Feed", amount = 1200.0, date = now, notes = "Feed Batch: Grower"),
                ExpenseEntity(id = 3, category = "Feed", amount = 350.0, date = now, notes = "Additive: Binder added to Grower"),
                ExpenseEntity(id = 4, category = "Feed", amount = 250.0, date = now, notes = "Boda delivery for feed"),
                ExpenseEntity(id = 5, category = "Health & Vet", amount = 600.0, date = now, notes = "Treatment - Oxy"),
                ExpenseEntity(id = 6, category = "Labor", amount = 1500.0, date = now, notes = "Casual attendant wage")
            )
        )

        val pnl = PnLCalculator.computePnL(dayMidnight(7), feedDao, healthDao, marketDao, pigDao, expenseDao)
        assertEquals(20000.0, pnl.totalRevenue, 0.01)
        assertEquals(4250.0, pnl.feedCost, 0.01) // 4000 purchase + 250 genuine transport; skips Procurement/Feed Batch/Additive duplicates
        assertEquals(600.0, pnl.healthCost, 0.01)
        assertEquals(1500.0, pnl.otherExpensesCost, 0.01) // 1500 Labor only; "Health & Vet" excluded
        assertEquals(13650.0, pnl.netProfit, 0.01)
        assertEquals(3175.0, pnl.costPerPig, 0.01)
    }

    @Test
    fun promotionEngine_alignsStageThresholdsWithDbAndProtectsBreedingRoles() = runBlocking {
        val pigDao = FakePigDao(mutableListOf(
            PigEntity(id = 1, tag_number = "G1", breed = "LW", sex = "M", birth_date = dayMidnight(120), source = "Born", pen_id = 1, batch_id = null, current_stage_id = 1),
            PigEntity(id = 2, tag_number = "S1", breed = "LW", sex = "F", birth_date = dayMidnight(300), source = "Born", pen_id = 2, batch_id = null, current_stage_id = 6)
        ))
        val stageDao = FakeGrowthStageDao(emptyList())
        val alertDao = FakeAlertDao()
        val engine = PromotionEngine(pigDao, stageDao, alertDao)

        assertEquals(1L, engine.autoEvaluateWeightStage(1L, 5.0))
        assertEquals(2L, engine.autoEvaluateWeightStage(1L, 10.0))
        assertEquals(3L, engine.autoEvaluateWeightStage(1L, 30.0))
        assertEquals(4L, engine.autoEvaluateWeightStage(1L, 70.0))
        assertEquals(5L, engine.autoEvaluateWeightStage(1L, 95.0))
        assertTrue(alertDao.alerts.any { it.type == "Market Ready" && it.related_pig_id == 1L })

        // Breeding sow (stage 6) must NOT be downgraded/overwritten to Market Ready (5)
        assertEquals(6L, engine.autoEvaluateWeightStage(2L, 180.0))
        assertEquals(6L, pigDao.getPigById(2L)!!.current_stage_id)
    }

    @Test
    fun getTodayFeedingStatus_marksManualFullHerdAsLoggedToday() = runBlocking {
        val birth = dayMidnight(100)
        val pigDao = FakePigDao(mutableListOf(
            PigEntity(id = 1, tag_number = "G1", breed = "LW", sex = "M", birth_date = birth, source = "Born", pen_id = 1, batch_id = null, current_stage_id = 3),
            PigEntity(id = 2, tag_number = "G2", breed = "LW", sex = "F", birth_date = birth, source = "Born", pen_id = 1, batch_id = null, current_stage_id = 3)
        ))
        val stageDao = FakeGrowthStageDao(listOf(GrowthStageEntity(id = 3, name = "Grower", min_age_weeks = 10, max_age_weeks = 16, min_weight_kg = 25.0, max_weight_kg = 60.0, display_order = 3)))
        val feedDao = FakeFeedDao()
        val batchDao = FakeMixedBatchDao(mutableListOf())
        val breedingDao = FakeBreedingDao()

        val morningTs = dayMidnight(0) + 7 * 3600000L
        feedDao.insertFeedingLog(FeedingLogEntity(date = morningTs, feeding_time = "Morning", quantity_kg = 4.0, num_pigs = 2, target_scope = "Full Herd"))

        val status = AutoFeedingEngine.getTodayFeedingStatus(feedDao, pigDao, stageDao, breedingDao, batchDao, morningTs + 3600000L)
        assertTrue(status.isLoggedToday)
        assertEquals(4.0, status.totalKgLoggedToday, 0.01)
        assertEquals(2, status.totalPigsFedToday)
    }

    @Test
    fun adgAndFcrCalculations_areExactWithFractionalDays() {
        val t0 = 1_700_000_000_000L
        val records = listOf(
            WeightRecordEntity(id = 1, pig_id = 1, date = t0, weight_kg = 40.0),
            WeightRecordEntity(id = 2, pig_id = 1, date = t0 + 36L * 3600_000L, weight_kg = 41.2) // 1.5 days later
        )
        assertEquals(0.8, FeedCalculator.calculateADG(records), 0.01)
        assertEquals(2.8, FeedCalculator.calculateFCR(14.0, 5.0), 0.001)
        assertEquals(0.0, FeedCalculator.calculateFCR(14.0, 0.0), 0.001)
    }

    @Test
    fun fuzzyMatchIngredient_separatesCottonSeedcakeFromSunflowerAndMaize() {
        val inv = listOf(
            FeedIngredientEntity(id = 1L, name = "Cotton Seedcake", stock_kg = 20.0, cost_per_kg = 35.0, reorder_level = 5.0),
            FeedIngredientEntity(id = 2L, name = "Fish Meal Omena", stock_kg = 10.0, cost_per_kg = 150.0, reorder_level = 2.0),
            FeedIngredientEntity(id = 3L, name = "Lime", stock_kg = 5.0, cost_per_kg = 15.0, reorder_level = 1.0),
            FeedIngredientEntity(id = 4L, name = "Premix Booster", stock_kg = 5.0, cost_per_kg = 200.0, reorder_level = 1.0),
            FeedIngredientEntity(id = 5L, name = "Sunflower", stock_kg = 20.0, cost_per_kg = 60.0, reorder_level = 5.0),
            FeedIngredientEntity(id = 6L, name = "Wheat Bran", stock_kg = 30.0, cost_per_kg = 35.0, reorder_level = 5.0),
            FeedIngredientEntity(id = 7L, name = "Whole Maize Meal", stock_kg = 50.0, cost_per_kg = 40.0, reorder_level = 10.0)
        )

        assertEquals(1L, fuzzyMatchIngredient("Cotton Seedcake", inv)?.id)
        assertEquals(5L, fuzzyMatchIngredient("Sunflower Cake", inv)?.id)
        assertEquals(6L, fuzzyMatchIngredient("Wheat Bran / Pollard", inv)?.id)
        assertEquals(7L, fuzzyMatchIngredient("Whole Ground Maize", inv)?.id)
        assertEquals(2L, fuzzyMatchIngredient("Fishmeal/Omena", inv)?.id)
        assertEquals(4L, fuzzyMatchIngredient("2% Pig Feed Premix", inv)?.id)
        // Must NOT match "Soybean Meal" onto "Whole Maize Meal" or "Fish Meal" when soy is unstocked
        assertNull(fuzzyMatchIngredient("Soybean Meal", inv))
    }

    @Test
    fun pnlCalculator_deduplicatesAdditiveTransfersAndRespectsEndDateBounds() = runBlocking {
        val restockTs = dayMidnight(20) + 11 * 3600000L
        val additiveTs = restockTs + 120_000L // 2 mins later: moved same stock into a batch
        val lateSaleTs = dayMidnight(2) + 12 * 3600000L

        val pigDao = FakePigDao(mutableListOf(
            PigEntity(id = 1, tag_number = "p1", breed = "LW", sex = "F", birth_date = dayMidnight(90), source = "Purchased", pen_id = 1, batch_id = null, current_stage_id = 3)
        ))
        val feedDao = FakeFeedDao(
            purchases = mutableListOf(
                FeedPurchaseEntity(id = 10, ingredient_id = 10, date = restockTs, quantity_kg = 3.0, total_cost = 360.0),
                FeedPurchaseEntity(id = 14, ingredient_id = 10, date = additiveTs, quantity_kg = 3.0, total_cost = 360.0), // Legacy duplicate additive row
                FeedPurchaseEntity(id = 20, ingredient_id = 7, date = lateSaleTs, quantity_kg = 30.0, total_cost = 1200.0)
            )
        )
        val healthDao = FakeHealthDao(mutableListOf(
            HealthEventEntity(id = 1, pig_id = 1, date = lateSaleTs, type = "Treatment", product = "Oxy", dosage = "2ml", route = "Inj", cost = 500.0)
        ))
        val marketDao = FakeMarketDao(mutableListOf(
            SaleEntity(id = 1, buyer_id = 1, date = lateSaleTs, pig_ids_json = "[9]", total_weight = 90.0, price_per_kg = 300.0, total_amount = 27000.0, payment_status = "Paid")
        ))
        val expenseDao = FakeExpenseDao(mutableListOf(
            ExpenseEntity(id = 10, category = "Feed", amount = 360.0, date = restockTs, notes = "Restock: Soybean Meal +3.0kg"),
            ExpenseEntity(id = 12, category = "Feed", amount = 360.0, date = additiveTs, notes = "Additive: Soybean Meal (3kg) added to Farm Formulated Mix"),
            ExpenseEntity(id = 20, category = "Feed", amount = 1200.0, date = lateSaleTs, notes = "Restock: Whole Maize Meal +30.0kg")
        ))

        // Full range up to today: duplicate 360 additive must be ignored (360 + 1200 = 1560 feed)
        val fullPnl = PnLCalculator.computePnL(dayMidnight(30), feedDao, healthDao, marketDao, pigDao, expenseDao)
        assertEquals(27000.0, fullPnl.totalRevenue, 0.01)
        assertEquals(1560.0, fullPnl.feedCost, 0.01)
        assertEquals(500.0, fullPnl.healthCost, 0.01)
        assertEquals(24940.0, fullPnl.netProfit, 0.01)

        // Custom endDateMs before lateSaleTs: excludes 27,000 sale, 1,200 maize, and 500 health
        val boundedPnl = PnLCalculator.computePnL(
            startDateMs = dayMidnight(30),
            feedDao = feedDao,
            healthDao = healthDao,
            marketDao = marketDao,
            pigDao = pigDao,
            expenseDao = expenseDao,
            endDateMs = dayMidnight(10)
        )
        assertEquals(0.0, boundedPnl.totalRevenue, 0.01)
        assertEquals(360.0, boundedPnl.feedCost, 0.01)
        assertEquals(0.0, boundedPnl.healthCost, 0.01)
        assertEquals(-360.0, boundedPnl.netProfit, 0.01)
    }

    @Test
    fun pnlCalculator_includesPigPurchasesStandaloneMedsAndGenuineIngredientAdditives() = runBlocking {
        val nov10 = dayMidnight(36) + 18 * 3600000L
        val dec10 = dayMidnight(6) + 10 * 3600000L
        val dec12 = dayMidnight(4) + 10 * 3600000L

        val pigDao = FakePigDao(mutableListOf(
            PigEntity(
                id = 1, tag_number = "p1", breed = "LW", sex = "F", birth_date = nov10,
                source = "Purchased", pen_id = 1, batch_id = null, current_stage_id = 3,
                purchase_price = 2600.0, transport_cost = 100.0
            ),
            PigEntity(
                id = 2, tag_number = "p2", breed = "LW", sex = "F", birth_date = nov10,
                source = "Purchased", pen_id = 1, batch_id = null, current_stage_id = 3,
                purchase_price = 2600.0, transport_cost = 100.0
            )
        ))
        // p1 has explicit Purchase expense; p2 simulates edited/unlogged pig whose purchase cost must still count
        val feedDao = FakeFeedDao(
            purchases = mutableListOf(
                FeedPurchaseEntity(id = 1, ingredient_id = 7, date = dec10, quantity_kg = 25.0, total_cost = 1000.0),
                FeedPurchaseEntity(id = 2, ingredient_id = 7, date = dec12, quantity_kg = 2.0, total_cost = 400.0) // Genuine external binder added via addAdditiveToIngredient
            )
        )
        val healthDao = FakeHealthDao(mutableListOf(
            HealthEventEntity(id = 1, pig_id = 1, date = nov10, type = "Deworming", product = "Ivanor", dosage = "1ml", route = "Herd", cost = 280.0)
        ))
        val marketDao = FakeMarketDao()
        val expenseDao = FakeExpenseDao(mutableListOf(
            ExpenseEntity(id = 1, category = "Purchase", amount = 2700.0, date = nov10, target_id = "p1", notes = "Purchase of pig #p1"),
            // Legacy duplicate health expenses on exact same event must NOT triple count
            ExpenseEntity(id = 2, category = "Health & Vet", amount = 280.0, date = nov10, notes = "Deworming - Ivanor (1ml)"),
            ExpenseEntity(id = 3, category = "Health & Vet", amount = 280.0, date = nov10, notes = "Health Event (Deworming): Routine"),
            // Standalone manual medication purchase (bottle of Oxy) MUST count!
            ExpenseEntity(id = 4, category = "Health & Vet", amount = 650.0, date = dec10, notes = "Oxytetracycline bottle"),
            // Genuine external additive expense with "(+2.0kg)" must keep FeedPurchaseEntity id=2 counted (not treated as batch transfer duplicate)
            ExpenseEntity(id = 5, category = "Feed", amount = 400.0, date = dec12, notes = "Additive: Toxin Binder added to Whole Maize Meal (+2.0kg)"),
            ExpenseEntity(id = 6, category = "Labor", amount = 1500.0, date = dec10, notes = "Casual attendant wage")
        ))

        val allTime = PnLCalculator.computePnL(0L, feedDao, healthDao, marketDao, pigDao, expenseDao)
        assertEquals(5400.0, allTime.pigPurchasesCost, 0.01) // 2700 logged (p1) + 2700 reconciled (p2)
        assertEquals(1400.0, allTime.feedCost, 0.01) // 1000 + 400 genuine additive
        assertEquals(930.0, allTime.healthCost, 0.01) // 280 event + 650 standalone bottle; 0 double-count of id=2,3
        assertEquals(1500.0, allTime.overheadsCost, 0.01) // 1500 labor
        assertEquals(6900.0, allTime.otherExpensesCost, 0.01) // 5400 + 1500
        assertEquals(-9230.0, allTime.netProfit, 0.01) // 0 - (5400 + 1400 + 930 + 1500)
    }

    @Test
    fun saleEconomicsCalculator_attributesLifetimeStageLogsEvenWithEmptyStageTable() {
        val bornBeforeLogs = dayMidnight(90)
        val purchasedPig = PigEntity(
            id = 1, tag_number = "p1", breed = "LW", sex = "F", birth_date = bornBeforeLogs,
            source = "Purchased", pen_id = 1, batch_id = null, current_stage_id = 3,
            purchase_price = 2600.0, transport_cost = 100.0
        )
        val bornPig = PigEntity(
            id = 2, tag_number = "b1", breed = "LW", sex = "M", birth_date = bornBeforeLogs,
            source = "Born", pen_id = 2, batch_id = null, current_stage_id = 3
        )
        val logs = listOf(
            // Earlier stage (Weaners) Category log: 30 kg @ KSh 50/kg across 2 pigs (15 kg = KSh 750 per pig)
            FeedingLogEntity(id = 1, date = dayMidnight(25), feeding_time = "Daily Ration", quantity_kg = 30.0, num_pigs = 2, target_scope = "Category", category = "Weaners", cost_per_kg = 50.0),
            // Current stage (Growers) Category log: 40 kg @ KSh 55/kg across 2 pigs (20 kg = KSh 1100 per pig)
            FeedingLogEntity(id = 2, date = dayMidnight(5), feeding_time = "Daily Ration", quantity_kg = 40.0, num_pigs = 2, target_scope = "Category", category = "Growers", cost_per_kg = 55.0),
            // Future-newborn exclusion check: log BEFORE pig birth_date must not bill bornPig if born later
            FeedingLogEntity(id = 3, date = dayMidnight(120), feeding_time = "Morning", quantity_kg = 100.0, num_pigs = 2, target_scope = "Full Herd", cost_per_kg = 50.0)
        )

        val summaryPurchased = FeedCalculator.computeProjectedSaleEconomics(
            selectedPigs = listOf(purchasedPig),
            totalWeightKg = 50.0,
            pricePerKg = 300.0,
            feedingLogs = logs,
            mixedBatches = emptyList(),
            ingredients = emptyList(),
            healthEvents = listOf(HealthEventEntity(id = 1, pig_id = 1, date = dayMidnight(20), type = "Deworming", product = "Ivanor", dosage = "1ml", route = "Herd", cost = 93.33)),
            stages = emptyList() // Empty DB growth_stages table must still resolve via DEFAULT_STAGES
        )
        // Feed = 750 (Weaners) + 1100 (Growers) = 1850; Meds = 93.33; Base = 2700 => Inv = 4643.33; Rev = 15000 => Profit = 10356.67
        assertEquals(1850.0, summaryPurchased.totalFeedCost, 0.01)
        assertEquals(93.33, summaryPurchased.totalMedCost, 0.01)
        assertEquals(2700.0, summaryPurchased.totalBaseCost, 0.01)
        assertEquals(10356.67, summaryPurchased.projectedProfit, 0.05)

        val summaryBorn = FeedCalculator.computeProjectedSaleEconomics(
            selectedPigs = listOf(bornPig),
            totalWeightKg = 50.0,
            pricePerKg = 300.0,
            feedingLogs = logs,
            mixedBatches = emptyList(),
            ingredients = emptyList(),
            healthEvents = emptyList(),
            stages = emptyList()
        )
        // Born pig with no purchase_price must have 0.0 purchase/base cost (not phantom 2500.0)
        assertEquals(0.0, summaryBorn.totalBaseCost, 0.01)
        assertEquals(1850.0, summaryBorn.totalFeedCost, 0.01)
        assertEquals(13150.0, summaryBorn.projectedProfit, 0.01)
    }

    @Test
    fun pnlCalculator_separatesBuildingMaterialsInputMaterialsAndOpsOverheads() = runBlocking {
        val d1 = dayMidnight(5) + 10 * 3600000L
        val d2 = dayMidnight(2) + 10 * 3600000L

        val pigDao = FakePigDao(mutableListOf(
            PigEntity(id = 1, tag_number = "p1", breed = "LW", sex = "F", birth_date = dayMidnight(90), source = "Born", pen_id = 1, batch_id = null, current_stage_id = 3)
        ))
        val feedDao = FakeFeedDao()
        val healthDao = FakeHealthDao()
        val marketDao = FakeMarketDao(mutableListOf(
            SaleEntity(id = 1, buyer_id = 1, date = d2, pig_ids_json = "[9]", total_weight = 100.0, price_per_kg = 300.0, total_amount = 30000.0, payment_status = "Paid")
        ))
        val expenseDao = FakeExpenseDao(mutableListOf(
            ExpenseEntity(id = 1, category = "Building Materials", amount = 4500.0, date = d1, target_scope = "Pig House / Pen", target_id = "Main Pig House", payee = "Kitale Hardware", notes = "Cement (50kg Bag) (6 bags @ KSh 750)"),
            ExpenseEntity(id = 2, category = "Housing", amount = 3200.0, date = d1, target_scope = "Pig House / Pen", target_id = "Pen B2", payee = "Timber Yard", notes = "Timber 4x2"),
            ExpenseEntity(id = 3, category = "Input Materials", amount = 2800.0, date = d2, target_scope = "Pig House / Pen", target_id = "Grower Pen", payee = "Agrovet", notes = "Nipple Drinkers (8 pcs @ KSh 350)"),
            ExpenseEntity(id = 4, category = "Equipment", amount = 1200.0, date = d2, target_scope = "Herd", payee = "Agrovet", notes = "Creep Feeder"),
            ExpenseEntity(id = 5, category = "Repairs & Maintenance", amount = 600.0, date = d2, target_scope = "Pig House / Pen", payee = "Welder", notes = "Gate latch repair"),
            ExpenseEntity(id = 6, category = "Labor", amount = 1000.0, date = d2, target_scope = "Herd", payee = "Attendant", notes = "Daily care")
        ))

        val pnl = PnLCalculator.computePnL(dayMidnight(10), feedDao, healthDao, marketDao, pigDao, expenseDao)
        assertEquals(7700.0, pnl.buildingMaterialsCost, 0.01) // 4500 Building Materials + 3200 Housing
        assertEquals(4000.0, pnl.inputMaterialsCost, 0.01)    // 2800 Input Materials + 1200 Equipment
        assertEquals(1600.0, pnl.operationalOverheadsCost, 0.01) // 600 Repairs + 1000 Labor
        assertEquals(13300.0, pnl.overheadsCost, 0.01)
        assertEquals(16700.0, pnl.netProfit, 0.01) // 30000 - 13300
    }
}
