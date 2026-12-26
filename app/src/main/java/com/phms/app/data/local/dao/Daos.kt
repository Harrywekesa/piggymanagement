package com.phms.app.data.local.dao

import androidx.room.*
import com.phms.app.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PigDao {
    @Query("SELECT * FROM pigs ORDER BY id DESC")
    fun getAllPigs(): Flow<List<PigEntity>>

    @Query("SELECT * FROM pigs WHERE status = 'Active' ORDER BY id DESC")
    fun getActivePigs(): Flow<List<PigEntity>>

    @Query("SELECT * FROM pigs WHERE status = 'Active'")
    suspend fun getActivePigsSync(): List<PigEntity>

    @Query("SELECT * FROM pigs ORDER BY id DESC")
    suspend fun getAllPigsSync(): List<PigEntity>

    @Query("SELECT * FROM pigs WHERE id = :id")
    suspend fun getPigById(id: Long): PigEntity?

    @Query("SELECT * FROM pigs WHERE tag_number = :tagNumber LIMIT 1")
    suspend fun getPigByTag(tagNumber: String): PigEntity?

    @Query("SELECT * FROM pigs WHERE batch_id = :batchId AND status = 'Active'")
    suspend fun getPigsByBatchSync(batchId: Long): List<PigEntity>

    @Query("SELECT * FROM pigs WHERE pen_id = :penId AND status = 'Active'")
    suspend fun getPigsByPenSync(penId: Long): List<PigEntity>

    @Query("SELECT * FROM pigs WHERE dam_id = :sowId ORDER BY id DESC")
    suspend fun getOffspringForSowSync(sowId: Long): List<PigEntity>

    @Query("SELECT * FROM pigs WHERE sire_id = :boarId ORDER BY id DESC")
    suspend fun getOffspringForBoarSync(boarId: Long): List<PigEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPig(pig: PigEntity): Long

    @Update
    suspend fun updatePig(pig: PigEntity)

    @Query("UPDATE pigs SET status = :status WHERE id = :pigId")
    suspend fun updatePigStatus(pigId: Long, status: String)

    @Query("UPDATE pigs SET current_stage_id = :stageId, pen_id = COALESCE(:newPenId, pen_id) WHERE id = :pigId")
    suspend fun promotePig(pigId: Long, stageId: Long, newPenId: Long?)

    // Weight Records
    @Query("SELECT * FROM weight_records WHERE pig_id = :pigId ORDER BY date ASC")
    fun getWeightsForPig(pigId: Long): Flow<List<WeightRecordEntity>>

    @Query("SELECT * FROM weight_records WHERE pig_id = :pigId ORDER BY date DESC")
    suspend fun getWeightsForPigSync(pigId: Long): List<WeightRecordEntity>

    @Query("SELECT * FROM weight_records ORDER BY date ASC")
    suspend fun getAllWeightRecordsSync(): List<WeightRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWeightRecord(record: WeightRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllPigs(pigs: List<PigEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllWeightRecords(records: List<WeightRecordEntity>)

    @Query("DELETE FROM pigs")
    suspend fun deleteAllPigs()

    @Query("DELETE FROM weight_records")
    suspend fun deleteAllWeightRecords()
}

@Dao
interface PenDao {
    @Query("SELECT * FROM pens ORDER BY name ASC")
    fun getAllPens(): Flow<List<PenEntity>>

    @Query("SELECT * FROM pens ORDER BY name ASC")
    suspend fun getAllPensSync(): List<PenEntity>

    @Query("SELECT * FROM pens WHERE id = :id")
    suspend fun getPenById(id: Long): PenEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPen(pen: PenEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllPens(pens: List<PenEntity>)

    @Update
    suspend fun updatePen(pen: PenEntity)

    @Query("DELETE FROM pens")
    suspend fun deleteAllPens()
}

@Dao
interface BatchDao {
    @Query("SELECT * FROM batches ORDER BY created_date DESC")
    fun getAllBatches(): Flow<List<BatchEntity>>

    @Query("SELECT * FROM batches ORDER BY created_date DESC")
    suspend fun getAllBatchesSync(): List<BatchEntity>

    @Query("SELECT * FROM batches WHERE id = :id")
    suspend fun getBatchById(id: Long): BatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(batch: BatchEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllBatches(batches: List<BatchEntity>)

    @Update
    suspend fun updateBatch(batch: BatchEntity)

    @Query("DELETE FROM batches")
    suspend fun deleteAllBatches()
}

@Dao
interface GrowthStageDao {
    @Query("SELECT * FROM growth_stages ORDER BY display_order ASC")
    fun getAllStages(): Flow<List<GrowthStageEntity>>

    @Query("SELECT * FROM growth_stages ORDER BY display_order ASC")
    suspend fun getAllStagesSync(): List<GrowthStageEntity>

    @Query("SELECT * FROM growth_stages WHERE id = :id")
    suspend fun getStageById(id: Long): GrowthStageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStage(stage: GrowthStageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStages(stages: List<GrowthStageEntity>)

    @Update
    suspend fun updateStage(stage: GrowthStageEntity)

    @Query("DELETE FROM growth_stages")
    suspend fun deleteAllStages()

    // Stage History
    @Query("SELECT * FROM pig_stage_history WHERE pig_id = :pigId ORDER BY promotion_date DESC")
    fun getStageHistoryForPig(pigId: Long): Flow<List<PigStageHistoryEntity>>

    @Query("SELECT * FROM pig_stage_history ORDER BY promotion_date DESC")
    suspend fun getAllStageHistorySync(): List<PigStageHistoryEntity>

    @Query("SELECT * FROM pig_stage_history WHERE id = :id")
    suspend fun getStageHistoryById(id: Long): PigStageHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStageHistory(history: PigStageHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllStageHistory(history: List<PigStageHistoryEntity>)

    @Update
    suspend fun updateStageHistory(history: PigStageHistoryEntity)

    @Query("DELETE FROM pig_stage_history")
    suspend fun deleteAllStageHistory()

    // Pen Occupancy
    @Query("SELECT * FROM pen_occupancy_history WHERE pen_id = :penId ORDER BY start_date DESC")
    fun getOccupancyForPen(penId: Long): Flow<List<PenOccupancyHistoryEntity>>

    @Query("SELECT * FROM pen_occupancy_history ORDER BY start_date DESC")
    suspend fun getAllOccupancyHistorySync(): List<PenOccupancyHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOccupancy(occupancy: PenOccupancyHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllOccupancyHistory(records: List<PenOccupancyHistoryEntity>)

    @Query("DELETE FROM pen_occupancy_history")
    suspend fun deleteAllOccupancyHistory()

    // Growth Targets
    @Query("SELECT * FROM growth_targets WHERE stage_id = :stageId ORDER BY week_number ASC")
    suspend fun getTargetsForStage(stageId: Long): List<GrowthTargetEntity>

    @Query("SELECT * FROM growth_targets ORDER BY id ASC")
    suspend fun getAllGrowthTargetsSync(): List<GrowthTargetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGrowthTargets(targets: List<GrowthTargetEntity>)

    @Query("DELETE FROM growth_targets")
    suspend fun deleteAllGrowthTargets()
}

@Dao
interface FeedDao {
    @Query("SELECT * FROM feed_ingredients ORDER BY name ASC")
    fun getAllIngredients(): Flow<List<FeedIngredientEntity>>

    @Query("SELECT * FROM feed_ingredients ORDER BY name ASC")
    suspend fun getAllIngredientsSync(): List<FeedIngredientEntity>

    @Query("SELECT * FROM feed_ingredients WHERE id = :id")
    suspend fun getIngredientById(id: Long): FeedIngredientEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIngredient(ingredient: FeedIngredientEntity): Long

    @Update
    suspend fun updateIngredient(ingredient: FeedIngredientEntity)

    @Query("UPDATE feed_ingredients SET stock_kg = stock_kg + :addedKg WHERE id = :ingredientId")
    suspend fun addStock(ingredientId: Long, addedKg: Double)

    @Query("UPDATE feed_ingredients SET stock_kg = CASE WHEN stock_kg - :deductedKg <= 0.01 THEN 0.0 ELSE stock_kg - :deductedKg END WHERE id = :ingredientId")
    suspend fun deductStock(ingredientId: Long, deductedKg: Double)

    // Formulas
    @Query("SELECT * FROM feed_formulas ORDER BY name ASC")
    fun getAllFormulas(): Flow<List<FeedFormulaEntity>>

    @Query("SELECT * FROM feed_formulas ORDER BY name ASC")
    suspend fun getAllFormulasSync(): List<FeedFormulaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFormula(formula: FeedFormulaEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllFormulas(formulas: List<FeedFormulaEntity>)

    @Query("DELETE FROM feed_formulas")
    suspend fun deleteAllFormulas()

    // Feeding Logs
    @Query("SELECT * FROM feeding_logs ORDER BY date DESC")
    fun getAllFeedingLogs(): Flow<List<FeedingLogEntity>>

    @Query("SELECT * FROM feeding_logs ORDER BY date DESC")
    suspend fun getAllFeedingLogsSync(): List<FeedingLogEntity>

    @Query("SELECT * FROM feeding_logs WHERE date >= :startDate ORDER BY date DESC")
    suspend fun getFeedingLogsSince(startDate: Long): List<FeedingLogEntity>

    @Query("SELECT * FROM feeding_logs WHERE date >= :startOfDayMs AND date < :endOfDayMs ORDER BY date DESC")
    suspend fun getFeedingLogsBetween(startOfDayMs: Long, endOfDayMs: Long): List<FeedingLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFeedingLog(log: FeedingLogEntity): Long

    // Purchases
    @Query("SELECT * FROM feed_purchases ORDER BY date DESC")
    fun getAllPurchases(): Flow<List<FeedPurchaseEntity>>

    @Query("SELECT * FROM feed_purchases ORDER BY date DESC")
    suspend fun getAllFeedPurchasesSync(): List<FeedPurchaseEntity>

    @Query("SELECT * FROM feed_purchases WHERE date >= :startDate")
    suspend fun getPurchasesSince(startDate: Long): List<FeedPurchaseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPurchase(purchase: FeedPurchaseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllIngredients(ingredients: List<FeedIngredientEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllFeedingLogs(logs: List<FeedingLogEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllFeedPurchases(purchases: List<FeedPurchaseEntity>)

    @Query("DELETE FROM feed_ingredients WHERE id = :id")
    suspend fun deleteIngredientById(id: Long)

    @Query("DELETE FROM feed_ingredients")
    suspend fun deleteAllIngredients()

    @Query("DELETE FROM feeding_logs")
    suspend fun deleteAllFeedingLogs()

    @Query("DELETE FROM feeding_logs WHERE date >= :startOfDayMs AND date < :endOfDayMs AND feeding_time = 'Daily Ration'")
    suspend fun deleteAutoFeedingLogsForDate(startOfDayMs: Long, endOfDayMs: Long)

    @Query("DELETE FROM feeding_logs WHERE id = :logId")
    suspend fun deleteFeedingLogById(logId: Long)

    @Query("SELECT * FROM feeding_logs WHERE id = :id")
    suspend fun getFeedingLogById(id: Long): FeedingLogEntity?

    @Query("SELECT * FROM feeding_logs WHERE date >= :startOfDayMs AND date < :endOfDayMs AND feeding_time = 'Daily Ration'")
    suspend fun getAutoFeedingLogsForDate(startOfDayMs: Long, endOfDayMs: Long): List<FeedingLogEntity>

    @Query("DELETE FROM feed_purchases")
    suspend fun deleteAllFeedPurchases()
}

@Dao
interface MixedBatchDao {
    @Query("SELECT * FROM mixed_batches ORDER BY created_date DESC")
    fun getAllMixedBatches(): Flow<List<MixedBatchEntity>>

    @Query("SELECT * FROM mixed_batches WHERE remaining_kg > 0.01 ORDER BY created_date DESC")
    fun getAvailableMixedBatches(): Flow<List<MixedBatchEntity>>

    @Query("SELECT * FROM mixed_batches ORDER BY created_date DESC")
    suspend fun getAllMixedBatchesSync(): List<MixedBatchEntity>

    @Query("SELECT * FROM mixed_batches WHERE id = :batchId")
    suspend fun getMixedBatchById(batchId: Long): MixedBatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMixedBatch(batch: MixedBatchEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllMixedBatches(batches: List<MixedBatchEntity>)

    @Update
    suspend fun updateMixedBatch(batch: MixedBatchEntity)

    @Query("UPDATE mixed_batches SET remaining_kg = CASE WHEN remaining_kg - :usedKg <= 0.01 THEN 0.0 ELSE remaining_kg - :usedKg END WHERE id = :batchId")
    suspend fun deductFromBatch(batchId: Long, usedKg: Double)

    @Query("UPDATE mixed_batches SET remaining_kg = MIN(total_kg, remaining_kg + :addedKg) WHERE id = :batchId")
    suspend fun addStockToBatch(batchId: Long, addedKg: Double)

    @Query("DELETE FROM mixed_batches WHERE id = :batchId")
    suspend fun deleteMixedBatch(batchId: Long)

    @Query("DELETE FROM mixed_batches")
    suspend fun deleteAllMixedBatches()
}

@Dao
interface HealthDao {
    @Query("SELECT * FROM health_events WHERE pig_id = :pigId ORDER BY date DESC")
    fun getEventsForPig(pigId: Long): Flow<List<HealthEventEntity>>

    @Query("SELECT * FROM health_events ORDER BY date DESC")
    fun getAllEvents(): Flow<List<HealthEventEntity>>

    @Query("SELECT * FROM health_events ORDER BY date DESC")
    suspend fun getAllEventsSync(): List<HealthEventEntity>

    @Query("SELECT * FROM health_events ORDER BY date DESC")
    suspend fun getAllHealthEventsSync(): List<HealthEventEntity> = getAllEventsSync()

    @Query("SELECT * FROM health_events WHERE pig_id = :pigId ORDER BY date DESC")
    suspend fun getEventsForPigSync(pigId: Long): List<HealthEventEntity>

    @Query("SELECT * FROM health_events WHERE withdrawal_days > 0 ORDER BY date DESC")
    suspend fun getEventsWithWithdrawal(): List<HealthEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHealthEvent(event: HealthEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllHealthEvents(events: List<HealthEventEntity>)

    @Query("DELETE FROM health_events")
    suspend fun deleteAllHealthEvents()

    // Symptoms
    @Query("SELECT * FROM symptoms ORDER BY date DESC")
    fun getAllSymptoms(): Flow<List<SymptomEntity>>

    @Query("SELECT * FROM symptoms ORDER BY date DESC")
    suspend fun getAllSymptomsSync(): List<SymptomEntity>

    @Query("SELECT * FROM symptoms WHERE date >= :startDate ORDER BY date DESC")
    suspend fun getSymptomsSince(startDate: Long): List<SymptomEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSymptom(symptom: SymptomEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllSymptoms(symptoms: List<SymptomEntity>)

    @Query("DELETE FROM symptoms")
    suspend fun deleteAllSymptoms()

    // Quarantine
    @Query("SELECT * FROM quarantine WHERE status = 'Active' ORDER BY start_date DESC")
    fun getActiveQuarantines(): Flow<List<QuarantineEntity>>

    @Query("SELECT * FROM quarantine ORDER BY start_date DESC")
    suspend fun getAllQuarantinesSync(): List<QuarantineEntity>

    @Query("SELECT * FROM quarantine WHERE pig_id = :pigId AND status = 'Active' LIMIT 1")
    suspend fun getActiveQuarantineForPig(pigId: Long): QuarantineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuarantine(quarantine: QuarantineEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllQuarantines(quarantines: List<QuarantineEntity>)

    @Query("UPDATE quarantine SET status = 'Cleared' WHERE id = :quarantineId")
    suspend fun clearQuarantine(quarantineId: Long)

    @Query("DELETE FROM quarantine")
    suspend fun deleteAllQuarantines()
}

@Dao
interface BreedingDao {
    @Query("SELECT * FROM breeding_events WHERE sow_id = :sowId ORDER BY date DESC")
    fun getBreedingForSow(sowId: Long): Flow<List<BreedingEventEntity>>

    @Query("SELECT * FROM breeding_events ORDER BY date DESC")
    suspend fun getAllBreedingEventsSync(): List<BreedingEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBreedingEvent(event: BreedingEventEntity): Long

    // Pregnancies
    @Query("SELECT * FROM pregnancies WHERE status = 'Active' ORDER BY expected_farrowing_date ASC")
    fun getActivePregnancies(): Flow<List<PregnancyEntity>>

    @Query("SELECT * FROM pregnancies WHERE status = 'Active' ORDER BY expected_farrowing_date ASC")
    suspend fun getActivePregnanciesSync(): List<PregnancyEntity>

    @Query("SELECT * FROM pregnancies ORDER BY insemination_date DESC")
    suspend fun getAllPregnanciesSync(): List<PregnancyEntity>

    @Query("SELECT * FROM pregnancies WHERE sow_id = :sowId AND status = 'Active' LIMIT 1")
    suspend fun getActivePregnancyForSow(sowId: Long): PregnancyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPregnancy(pregnancy: PregnancyEntity): Long

    @Update
    suspend fun updatePregnancy(pregnancy: PregnancyEntity)

    // Farrowing
    @Query("SELECT * FROM farrowing_records WHERE sow_id = :sowId ORDER BY farrowing_date DESC")
    fun getFarrowingForSow(sowId: Long): Flow<List<FarrowingRecordEntity>>

    @Query("SELECT * FROM farrowing_records ORDER BY farrowing_date DESC")
    suspend fun getAllFarrowingRecordsSync(): List<FarrowingRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFarrowingRecord(record: FarrowingRecordEntity): Long

    // Weaning
    @Query("SELECT * FROM weaning_records WHERE sow_id = :sowId ORDER BY weaning_date DESC")
    fun getWeaningForSow(sowId: Long): Flow<List<WeaningRecordEntity>>

    @Query("SELECT * FROM weaning_records ORDER BY weaning_date DESC")
    suspend fun getAllWeaningRecordsSync(): List<WeaningRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWeaningRecord(record: WeaningRecordEntity): Long

    // Gilt Heat Records
    @Query("SELECT * FROM gilt_heat_records ORDER BY heat_date DESC")
    fun getAllGiltHeatRecords(): Flow<List<GiltHeatRecordEntity>>

    @Query("SELECT * FROM gilt_heat_records ORDER BY heat_date DESC")
    suspend fun getAllGiltHeatRecordsSync(): List<GiltHeatRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGiltHeatRecord(record: GiltHeatRecordEntity): Long

    @Query("UPDATE gilt_heat_records SET status = :status WHERE id = :id")
    suspend fun updateGiltHeatStatus(id: Long, status: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllBreedingEvents(events: List<BreedingEventEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllPregnancies(pregnancies: List<PregnancyEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllFarrowingRecords(records: List<FarrowingRecordEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllWeaningRecords(records: List<WeaningRecordEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllGiltHeatRecords(records: List<GiltHeatRecordEntity>)

    @Query("DELETE FROM breeding_events")
    suspend fun deleteAllBreedingEvents()

    @Query("DELETE FROM pregnancies")
    suspend fun deleteAllPregnancies()

    @Query("DELETE FROM farrowing_records")
    suspend fun deleteAllFarrowingRecords()

    @Query("DELETE FROM weaning_records")
    suspend fun deleteAllWeaningRecords()

    @Query("DELETE FROM gilt_heat_records")
    suspend fun deleteAllGiltHeatRecords()
}

@Dao
interface AlertDao {
    // Only surface alerts whose created_date has arrived (≤ now), so future-dated
    // repeat-dose reminders (e.g. 90-day deworming) stay hidden until 7 days before due.
    @Query("SELECT * FROM alerts WHERE status = 'Active' AND created_date <= :now ORDER BY CASE priority WHEN 'Critical' THEN 1 WHEN 'High' THEN 2 WHEN 'Medium' THEN 3 ELSE 4 END, created_date DESC")
    fun getActiveAlerts(now: Long = System.currentTimeMillis()): Flow<List<AlertEntity>>

    @Query("SELECT * FROM alerts WHERE status = 'Active' AND priority = 'Critical' AND created_date <= :now")
    fun getCriticalAlerts(now: Long = System.currentTimeMillis()): Flow<List<AlertEntity>>

    @Query("SELECT * FROM alerts ORDER BY created_date DESC")
    fun getAllAlerts(): Flow<List<AlertEntity>>

    @Query("SELECT * FROM alerts ORDER BY created_date DESC")
    suspend fun getAllAlertsSync(): List<AlertEntity>

    @Query("SELECT * FROM alerts WHERE status = 'Active' AND created_date <= :now")
    suspend fun getActiveAlertsSync(now: Long = System.currentTimeMillis()): List<AlertEntity>

    @Query("SELECT * FROM alerts WHERE type = :type AND related_pig_id = :pigId AND status = 'Active' LIMIT 1")
    suspend fun getActiveAlertForPig(type: String, pigId: Long): AlertEntity?

    @Query("SELECT * FROM alerts WHERE type = :type AND message = :message AND status = 'Active' LIMIT 1")
    suspend fun getActiveAlertByTypeAndMessage(type: String, message: String): AlertEntity?

    @Query("SELECT * FROM alerts WHERE type = :type AND message LIKE '%' || :keyword || '%' AND status = 'Active' LIMIT 1")
    suspend fun getActiveAlertByKeyword(type: String, keyword: String): AlertEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(alert: AlertEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllAlerts(alerts: List<AlertEntity>)

    @Query("UPDATE alerts SET status = 'Done' WHERE id = :alertId")
    suspend fun markAlertDone(alertId: Long)

    @Query("UPDATE alerts SET status = 'Snoozed', snoozed_until = :snoozedUntil WHERE id = :alertId")
    suspend fun snoozeAlert(alertId: Long, snoozedUntil: Long)

    @Query("DELETE FROM alerts WHERE type = :type")
    suspend fun deleteAlertsByType(type: String)

    @Query("DELETE FROM alerts")
    suspend fun deleteAllAlerts()
}

@Dao
interface MarketDao {
    @Query("SELECT * FROM buyers ORDER BY name ASC")
    fun getAllBuyers(): Flow<List<BuyerEntity>>

    @Query("SELECT * FROM buyers ORDER BY name ASC")
    suspend fun getAllBuyersSync(): List<BuyerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBuyer(buyer: BuyerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllBuyers(buyers: List<BuyerEntity>)

    @Update
    suspend fun updateBuyer(buyer: BuyerEntity)

    @Delete
    suspend fun deleteBuyer(buyer: BuyerEntity)

    @Query("DELETE FROM buyers WHERE id = :id")
    suspend fun deleteBuyerById(id: Long)

    @Query("DELETE FROM buyers WHERE is_community = 1")
    suspend fun deleteCommunityBuyers()

    // Sales
    @Query("SELECT * FROM sales ORDER BY date DESC")
    fun getAllSales(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales ORDER BY date DESC")
    suspend fun getAllSalesSync(): List<SaleEntity>

    @Query("SELECT * FROM sales WHERE date >= :startDate ORDER BY date DESC")
    suspend fun getSalesSince(startDate: Long): List<SaleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSale(sale: SaleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllSales(sales: List<SaleEntity>)

    @Query("DELETE FROM buyers")
    suspend fun deleteAllBuyers()

    @Query("DELETE FROM sales")
    suspend fun deleteAllSales()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY date DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY date DESC")
    suspend fun getAllExpensesSync(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE date >= :startDate ORDER BY date DESC")
    suspend fun getExpensesSince(startDate: Long): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllExpenses(expenses: List<ExpenseEntity>)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :expenseId")
    suspend fun deleteExpenseById(expenseId: Long)

    @Query("DELETE FROM expenses WHERE LOWER(category) = 'feed'")
    suspend fun deleteFeedExpenses()

    @Query("DELETE FROM expenses")
    suspend fun deleteAllExpenses()
}

