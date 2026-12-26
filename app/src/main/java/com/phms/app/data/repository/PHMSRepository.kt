package com.phms.app.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.phms.app.data.backup.BackupManager
import com.phms.app.data.backup.BackupResult
import com.phms.app.data.local.database.AppDatabase
import com.phms.app.data.local.entity.*
import com.phms.app.domain.engine.OutbreakDetector
import com.phms.app.domain.engine.PromotionEngine
import com.phms.app.domain.engine.WithdrawalTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class PHMSRepository(val db: AppDatabase) {

    val pigDao = db.pigDao()
    val penDao = db.penDao()
    val batchDao = db.batchDao()
    val growthStageDao = db.growthStageDao()
    val feedDao = db.feedDao()
    val healthDao = db.healthDao()
    val breedingDao = db.breedingDao()
    val alertDao = db.alertDao()
    val marketDao = db.marketDao()
    val expenseDao = db.expenseDao()
    val mixedBatchDao = db.mixedBatchDao()

    val promotionEngine = PromotionEngine(pigDao, growthStageDao, alertDao)

    // Pig Flow
    val allActivePigs: Flow<List<PigEntity>> = pigDao.getActivePigs()
    val allPens: Flow<List<PenEntity>> = penDao.getAllPens()
    val allBatches: Flow<List<BatchEntity>> = batchDao.getAllBatches()
    val allStages: Flow<List<GrowthStageEntity>> = growthStageDao.getAllStages()
    val activeAlerts: Flow<List<AlertEntity>> = alertDao.getActiveAlerts()
    val criticalAlerts: Flow<List<AlertEntity>> = alertDao.getCriticalAlerts()
    val allExpenses: Flow<List<ExpenseEntity>> = expenseDao.getAllExpenses()
    val allBuyers: Flow<List<BuyerEntity>> = marketDao.getAllBuyers()
    val allSales: Flow<List<SaleEntity>> = marketDao.getAllSales()
    val allFormulas: Flow<List<FeedFormulaEntity>> = feedDao.getAllFormulas()
    val allHealthEvents: Flow<List<HealthEventEntity>> = healthDao.getAllEvents()
    val allFeedingLogs: Flow<List<FeedingLogEntity>> = feedDao.getAllFeedingLogs()
    val allMixedBatches: Flow<List<MixedBatchEntity>> = mixedBatchDao.getAllMixedBatches()
    val availableMixedBatches: Flow<List<MixedBatchEntity>> = mixedBatchDao.getAvailableMixedBatches()

    suspend fun logFeedingAndDeductStock(
        penId: Long?,
        batchId: Long?,
        pigId: Long?,
        ingredientId: Long?,
        feedingTime: String,
        feedType: String,
        quantityPerPigKg: Double,
        numPigs: Int,
        targetScope: String = "Full Herd",
        category: String? = null,
        mixedBatchId: Long? = null,
        notes: String? = null,
        date: Long = System.currentTimeMillis()
    ): Long = withContext(Dispatchers.IO) {
        val totalConsumedKg = Math.round((quantityPerPigKg * numPigs) * 100.0) / 100.0

        db.withTransaction {
            var snapshotCostPerKg = 0.0
            var actualDeductedKg = 0.0

            // Deduct from mixed batch if fed from one
            if (mixedBatchId != null) {
                val batch = mixedBatchDao.getMixedBatchById(mixedBatchId)
                if (batch != null) {
                    snapshotCostPerKg = batch.cost_per_kg
                    actualDeductedKg = minOf(batch.remaining_kg.coerceAtLeast(0.0), totalConsumedKg)
                    if (actualDeductedKg > 0.0) {
                        mixedBatchDao.deductFromBatch(mixedBatchId, actualDeductedKg)
                    }
                }
            } else if (ingredientId != null) {
                val ing = feedDao.getIngredientById(ingredientId)
                if (ing != null) {
                    snapshotCostPerKg = ing.cost_per_kg
                    actualDeductedKg = minOf(ing.stock_kg.coerceAtLeast(0.0), totalConsumedKg)
                    if (actualDeductedKg > 0.0) {
                        feedDao.deductStock(ingredientId, actualDeductedKg)
                    }
                }
            }

            feedDao.insertFeedingLog(
                FeedingLogEntity(
                    pen_id = penId,
                    batch_id = batchId,
                    pig_id = pigId,
                    ingredient_id = ingredientId,
                    date = date,
                    feeding_time = feedingTime,
                    feed_type = feedType,
                    quantity_kg = totalConsumedKg,
                    num_pigs = numPigs,
                    target_scope = targetScope,
                    category = category,
                    mixed_batch_id = mixedBatchId,
                    notes = notes,
                    cost_per_kg = snapshotCostPerKg,
                    deducted_kg = actualDeductedKg
                )
            )
        }
    }

    suspend fun deleteFeedingLog(logId: Long) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val log = feedDao.getFeedingLogById(logId)
            if (log != null) {
                // Use exact deducted_kg snapshot for v10+ logs; fall back to quantity_kg for legacy v9 (null)
                val restoreKg = log.deducted_kg ?: log.quantity_kg
                if (restoreKg > 0.0) {
                    if (log.mixed_batch_id != null) {
                        mixedBatchDao.addStockToBatch(log.mixed_batch_id, restoreKg)
                    } else if (log.ingredient_id != null) {
                        feedDao.addStock(log.ingredient_id, restoreKg)
                    }
                }
                feedDao.deleteFeedingLogById(logId)
            }
        }
    }

    suspend fun ensureDefaultGrowthStages() = withContext(Dispatchers.IO) {
        if (growthStageDao.getAllStagesSync().isEmpty()) {
            growthStageDao.insertStages(com.phms.app.domain.calculator.FeedCalculator.DEFAULT_STAGES)
        }
    }

    suspend fun clearFeedData(
        clearLogs: Boolean = true,
        clearBatches: Boolean = true,
        clearIngredients: Boolean = false,
        clearPurchases: Boolean = false
    ) = withContext(Dispatchers.IO) {
        db.withTransaction {
            if (clearLogs) {
                feedDao.deleteAllFeedingLogs()
            }
            if (clearBatches) {
                mixedBatchDao.deleteAllMixedBatches()
            }
            if (clearIngredients) {
                feedDao.deleteAllIngredients()
            }
            if (clearPurchases) {
                feedDao.deleteAllFeedPurchases()
                expenseDao.deleteFeedExpenses()
            }
            alertDao.deleteAlertsByType("Low Feed")
        }
    }

    /**
     * Mixes a batch of feed from a formula. Each ingredient in [ingredientAmounts] is a pair
     * of (ingredientId, kgNeeded). Skipped ingredients (nullId or no stock) are recorded.
     * Returns the new MixedBatchEntity id.
     */
    data class IngredientMixItem(
        val ingredientId: Long?,   // null = skipped / not in inventory
        val name: String,
        val kgNeeded: Double,
        val costPerKg: Double,
        val include: Boolean       // user toggled to include or skip
    )

    suspend fun mixBatch(
        formulaName: String,
        totalBatchKg: Double,
        items: List<IngredientMixItem>,
        batchLabel: String? = null
    ): Long = withContext(Dispatchers.IO) {
        db.withTransaction {
            val now = System.currentTimeMillis()
            val includedItems = items.filter { it.include && it.ingredientId != null && it.kgNeeded > 0.0 }
            val skippedItems = items.filter { !it.include || it.ingredientId == null }
            val isComplete = skippedItems.isEmpty()

            // Deduct stock atomically from each included ingredient
            includedItems.forEach { item ->
                if (item.ingredientId != null) {
                    feedDao.deductStock(item.ingredientId, item.kgNeeded)
                }
            }

            // Compute actual batch weight (sum of included kgs)
            val actualKg = includedItems.sumOf { it.kgNeeded }
            val totalCost = includedItems.sumOf { it.kgNeeded * it.costPerKg }
            val costPerKg = if (actualKg > 0.0) totalCost / actualKg else 0.0

            val esc = { s: String -> s.replace("\\", "\\\\").replace("\"", "\\\"") }
            // Build JSON for included ingredients
            val usedJson = "[" + includedItems.joinToString(",") { item ->
                "{\"name\":\"${esc(item.name)}\",\"kg\":${item.kgNeeded},\"cost_per_kg\":${item.costPerKg}}"
            } + "]"
            val skippedJson = "[" + skippedItems.joinToString(",") { "\"${esc(it.name)}\"" } + "]"

            val name = batchLabel ?: run {
                val sdf = java.text.SimpleDateFormat("dd MMM", java.util.Locale.getDefault())
                "${formulaName} Mix - ${actualKg.toInt()} kg (${sdf.format(java.util.Date(now))})"
            }

            val batch = MixedBatchEntity(
                name = name,
                formula_name = formulaName,
                total_kg = actualKg,
                remaining_kg = actualKg,
                cost_per_kg = costPerKg,
                total_cost = totalCost,
                ingredients_used_json = usedJson,
                skipped_ingredients_json = skippedJson,
                is_complete_formula = isComplete,
                created_date = now
            )

            mixedBatchDao.insertMixedBatch(batch)
        }
    }

    suspend fun registerPreMixedBatch(
        name: String,
        formulaName: String,
        totalKg: Double,
        costPerKg: Double,
        notes: String? = null
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val totalCost = totalKg * costPerKg
        val batch = MixedBatchEntity(
            name = name,
            formula_name = formulaName,
            total_kg = totalKg,
            remaining_kg = totalKg,
            cost_per_kg = costPerKg,
            total_cost = totalCost,
            ingredients_used_json = "[]",
            skipped_ingredients_json = "[]",
            is_complete_formula = true,
            created_date = now,
            notes = notes
        )
        val batchId = mixedBatchDao.insertMixedBatch(batch)
        if (totalCost > 0.0) {
            feedDao.insertPurchase(
                FeedPurchaseEntity(
                    ingredient_id = 0L,
                    date = now,
                    quantity_kg = totalKg,
                    total_cost = totalCost
                )
            )
            expenseDao.insertExpense(
                ExpenseEntity(
                    category = "Feed",
                    amount = totalCost,
                    date = now,
                    target_scope = "Herd",
                    payee = "Feed Supplier",
                    notes = "Pre-mixed Batch: $name (${totalKg.toInt()}kg @ KSh ${costPerKg}/kg)"
                )
            )
        }
        batchId
    }

    suspend fun deleteMixedBatch(batchId: Long) = withContext(Dispatchers.IO) {
        mixedBatchDao.deleteMixedBatch(batchId)
    }

    suspend fun addAdditiveToMixedBatch(
        batchId: Long,
        additiveName: String,
        addedKg: Double,
        addedCost: Double,
        deductIngredientId: Long? = null
    ) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val batch = mixedBatchDao.getMixedBatchById(batchId) ?: return@withTransaction
            val newTotalKg = batch.total_kg + addedKg
            val newRemainingKg = batch.remaining_kg + addedKg
            val newTotalCost = batch.total_cost + addedCost
            // Value the remaining feed pool accurately so additive cost isn't diluted across already-fed kg
            val newCostPerKg = when {
                batch.remaining_kg > 0.0 && newRemainingKg > 0.0 -> {
                    ((batch.remaining_kg * batch.cost_per_kg) + addedCost) / newRemainingKg
                }
                addedKg > 0.0 && newRemainingKg > 0.0 -> {
                    addedCost / newRemainingKg
                }
                newTotalKg > 0.0 -> newTotalCost / newTotalKg
                else -> batch.cost_per_kg
            }
            val now = System.currentTimeMillis()

            val qtyStr = if (addedKg % 1.0 == 0.0) "${addedKg.toInt()}kg" else String.format(java.util.Locale.US, "%.2fkg", addedKg)
            val noteAddition = "Added $qtyStr $additiveName (+KSh ${addedCost.toInt()})"
            val updatedNotes = if (batch.notes.isNullOrBlank()) noteAddition else "${batch.notes} • $noteAddition"

            // Update ingredients_used_json to include the additive
            val costPerKg = if (addedKg > 0.0) addedCost / addedKg else 0.0
            val escapedName = additiveName.replace("\"", "\\\"")
            val itemJson = "{\"name\":\"$escapedName (Additive)\",\"kg\":$addedKg,\"cost_per_kg\":$costPerKg}"
            val curJson = batch.ingredients_used_json.trim()
            val updatedIngredientsJson = if (curJson.isBlank() || curJson == "[]") {
                "[$itemJson]"
            } else if (curJson.endsWith("]")) {
                curJson.substring(0, curJson.length - 1) + ",$itemJson]"
            } else {
                "[$itemJson]"
            }

            val updatedBatch = batch.copy(
                total_kg = newTotalKg,
                remaining_kg = newRemainingKg,
                total_cost = newTotalCost,
                cost_per_kg = newCostPerKg,
                ingredients_used_json = updatedIngredientsJson,
                notes = updatedNotes
            )
            mixedBatchDao.updateMixedBatch(updatedBatch)

            // Deduct inventory if selected
            if (deductIngredientId != null && deductIngredientId > 0L) {
                val ing = feedDao.getIngredientById(deductIngredientId)
                if (ing != null) {
                    val newStock = (ing.stock_kg - addedKg).coerceAtLeast(0.0)
                    feedDao.updateIngredient(ing.copy(stock_kg = newStock))
                }
            }

            // Only record a new purchase / expense when additive came from outside inventory (not already bought into stock)
            val deductedFromExistingStock = deductIngredientId != null && deductIngredientId > 0L
            if (!deductedFromExistingStock && addedCost > 0.0) {
                feedDao.insertPurchase(
                    FeedPurchaseEntity(
                        ingredient_id = 0L,
                        date = now,
                        quantity_kg = addedKg,
                        total_cost = addedCost
                    )
                )
                expenseDao.insertExpense(
                    ExpenseEntity(
                        category = "Feed",
                        amount = addedCost,
                        date = now,
                        target_scope = "Herd",
                        payee = "Additive Supplier",
                        notes = "Additive: $additiveName ($qtyStr) added to ${batch.name}"
                    )
                )
            }
        }
    }

    suspend fun adjustMixedBatchStock(
        batchId: Long,
        newRemainingKg: Double,
        newCostPerKg: Double? = null
    ) = withContext(Dispatchers.IO) {
        val batch = mixedBatchDao.getMixedBatchById(batchId) ?: return@withContext
        val clampedRem = newRemainingKg.coerceAtLeast(0.0)
        val newTotalKg = maxOf(batch.total_kg, clampedRem)
        val effCostPerKg = (newCostPerKg ?: batch.cost_per_kg).coerceAtLeast(0.0)
        val updatedTotalCost = if (newCostPerKg != null) newTotalKg * effCostPerKg else batch.total_cost
        mixedBatchDao.updateMixedBatch(
            batch.copy(
                remaining_kg = clampedRem,
                total_kg = newTotalKg,
                cost_per_kg = effCostPerKg,
                total_cost = updatedTotalCost
            )
        )
    }

    suspend fun addAdditiveToIngredient(
        ingredientId: Long,
        additiveName: String,
        addedKg: Double,
        addedCost: Double
    ) = withContext(Dispatchers.IO) {
        val ing = feedDao.getIngredientById(ingredientId) ?: return@withContext
        val newStock = ing.stock_kg + addedKg
        val currentTotalVal = ing.stock_kg * ing.cost_per_kg
        val newTotalVal = currentTotalVal + addedCost
        val newCostPerKg = if (newStock > 0.0) newTotalVal / newStock else ing.cost_per_kg
        val now = System.currentTimeMillis()

        feedDao.updateIngredient(
            ing.copy(
                stock_kg = newStock,
                cost_per_kg = newCostPerKg
            )
        )

        if (addedCost > 0.0) {
            feedDao.insertPurchase(
                FeedPurchaseEntity(
                    ingredient_id = ingredientId,
                    date = now,
                    quantity_kg = addedKg,
                    total_cost = addedCost
                )
            )
            expenseDao.insertExpense(
                ExpenseEntity(
                    category = "Feed",
                    amount = addedCost,
                    date = now,
                    target_scope = "Herd",
                    payee = "Feed Additive",
                    notes = "Additive: $additiveName added to ${ing.name} (+${addedKg}kg)"
                )
            )
        }
    }

    suspend fun getOffspringForSow(sowId: Long) = pigDao.getOffspringForSowSync(sowId)
    suspend fun getOffspringForBoar(boarId: Long) = pigDao.getOffspringForBoarSync(boarId)

    suspend fun getPigById(id: Long) = pigDao.getPigById(id)

    suspend fun savePig(pig: PigEntity): Long {
        val pigId = pigDao.insertPig(pig)
        // Log purchase + transport expense whenever cost is entered
        val totalCost = (pig.purchase_price ?: 0.0) + (pig.transport_cost ?: 0.0)
        if (totalCost > 0.0) {
            expenseDao.insertExpense(
                ExpenseEntity(
                    category = "Purchase",
                    amount = totalCost,
                    date = System.currentTimeMillis(),
                    target_scope = "Single Pig",
                    target_id = pig.tag_number,
                    payee = pig.origin_farm?.ifBlank { "Breeder" } ?: "Breeder",
                    notes = "Purchase of pig #${pig.tag_number} from ${pig.origin_farm ?: "Unknown farm"}"
                )
            )
        }
        return pigId
    }

    suspend fun updatePigWithExpenses(pig: PigEntity) = withContext(Dispatchers.IO) {
        val oldPig = pigDao.getPigById(pig.id)
        pigDao.updatePig(pig)
        val totalCost = (pig.purchase_price ?: 0.0) + (pig.transport_cost ?: 0.0)
        val allPurchases = expenseDao.getAllExpensesSync().filter {
            it.category.equals("Purchase", ignoreCase = true) ||
                it.category.equals("Pig Purchase", ignoreCase = true)
        }
        val oldTag = oldPig?.tag_number
        val matching = allPurchases.filter { exp ->
            exp.target_id.equals(pig.tag_number, ignoreCase = true) ||
                exp.notes.orEmpty().contains("#${pig.tag_number}", ignoreCase = true) ||
                (oldTag != null && (exp.target_id.equals(oldTag, ignoreCase = true) ||
                    exp.notes.orEmpty().contains("#$oldTag", ignoreCase = true)))
        }
        if (totalCost > 0.0) {
            if (matching.isNotEmpty()) {
                val primary = matching.first()
                expenseDao.updateExpense(
                    primary.copy(
                        amount = totalCost,
                        target_id = pig.tag_number,
                        payee = pig.origin_farm?.ifBlank { primary.payee } ?: primary.payee,
                        notes = "Purchase of pig #${pig.tag_number} from ${pig.origin_farm ?: "Unknown farm"}"
                    )
                )
                matching.drop(1).forEach { expenseDao.deleteExpenseById(it.id) }
            } else {
                expenseDao.insertExpense(
                    ExpenseEntity(
                        category = "Purchase",
                        amount = totalCost,
                        date = System.currentTimeMillis(),
                        target_scope = "Single Pig",
                        target_id = pig.tag_number,
                        payee = pig.origin_farm?.ifBlank { "Breeder" } ?: "Breeder",
                        notes = "Purchase of pig #${pig.tag_number} from ${pig.origin_farm ?: "Unknown farm"}"
                    )
                )
            }
        } else if (matching.isNotEmpty()) {
            matching.forEach { expenseDao.deleteExpenseById(it.id) }
        }
        Unit
    }

    suspend fun syncMissingPigPurchaseExpensesIfNeeded() = withContext(Dispatchers.IO) {
        val allPigs = pigDao.getAllPigsSync()
        val allExpenses = expenseDao.getAllExpensesSync().filter {
            it.category.equals("Purchase", ignoreCase = true) ||
                it.category.equals("Pig Purchase", ignoreCase = true)
        }
        allPigs.forEach { pig ->
            val expectedCost = (pig.purchase_price ?: 0.0) + (pig.transport_cost ?: 0.0)
            if (expectedCost > 0.0) {
                val hasRow = allExpenses.any { exp ->
                    exp.target_id.equals(pig.tag_number, ignoreCase = true) ||
                        exp.notes.orEmpty().contains("#${pig.tag_number}", ignoreCase = true)
                }
                if (!hasRow) {
                    expenseDao.insertExpense(
                        ExpenseEntity(
                            category = "Purchase",
                            amount = expectedCost,
                            date = pig.birth_date.coerceAtMost(System.currentTimeMillis()),
                            target_scope = "Single Pig",
                            target_id = pig.tag_number,
                            payee = pig.origin_farm?.ifBlank { "Breeder" } ?: "Breeder",
                            notes = "Purchase of pig #${pig.tag_number} from ${pig.origin_farm ?: "Unknown farm"}"
                        )
                    )
                }
            }
        }
    }

    suspend fun updatePigStatus(pigId: Long, status: String) = pigDao.updatePigStatus(pigId, status)

    suspend fun addWeightRecord(pigId: Long, weightKg: Double): Long {
        val id = pigDao.insertWeightRecord(WeightRecordEntity(pig_id = pigId, date = System.currentTimeMillis(), weight_kg = weightKg))
        // Auto stage promotion evaluation
        promotionEngine.autoEvaluateWeightStage(pigId, weightKg)
        return id
    }

    // Health Event Logging (Individual, Selected Pigs, Category, Herd)
    suspend fun logHealthEvent(
        targetScope: String,
        targetPigId: Long?,
        targetCategory: String?,
        type: String,
        product: String,
        dosage: String,
        cost: Double,
        vetName: String,
        notes: String?,
        withdrawalDays: Int = 0,
        diseaseName: String? = null,
        ageWeeks: Int? = null,
        weightKg: Double? = null,
        repeatIntervalDays: Int = 0,
        route: String? = null,
        targetPigIds: List<Long>? = null
    ) {
        val now = System.currentTimeMillis()
        val cleanRoute = route?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedTargetIds: List<Long> = when (targetScope) {
            "Single Pig" -> listOfNotNull(targetPigId)
            "Selected Pigs" -> targetPigIds.orEmpty().distinct()
            "Category" -> {
                val pigs = pigDao.getActivePigsSync()
                when (targetCategory) {
                    "Piglets" -> pigs.filter { it.current_stage_id == 1L }
                    "Weaners" -> pigs.filter { it.current_stage_id == 2L }
                    "Growers" -> pigs.filter { it.current_stage_id == 3L }
                    "Finishers" -> pigs.filter { it.current_stage_id in listOf(4L, 5L) }
                    "Sows" -> pigs.filter { it.sex.equals("F", true) && it.current_stage_id !in listOf(1L, 2L, 3L) && it.current_stage_id != 8L }
                    "Gilts" -> pigs.filter { it.sex.equals("F", true) && it.current_stage_id == 8L }
                    "Boars" -> pigs.filter { it.sex.equals("M", true) && it.current_stage_id !in listOf(1L, 2L, 3L) }
                    else -> pigs
                }.map { it.id }
            }
            "Herd" -> pigDao.getActivePigsSync().map { it.id }
            else -> listOfNotNull(targetPigId)
        }

        val defaultRoute = when (targetScope) {
            "Single Pig" -> "Oral/Inj"
            "Category", "Selected Pigs" -> "Group Treatment"
            "Herd" -> "Herd Mass Admin"
            else -> "Oral/Inj"
        }
        val finalRoute = cleanRoute ?: defaultRoute
        val costPerPig = if (resolvedTargetIds.isNotEmpty()) cost / resolvedTargetIds.size else cost

        for (pigId in resolvedTargetIds) {
            healthDao.insertHealthEvent(
                HealthEventEntity(
                    pig_id = pigId,
                    date = now,
                    type = type,
                    product = product,
                    dosage = dosage,
                    route = finalRoute,
                    withdrawal_days = withdrawalDays,
                    vet_name = vetName,
                    target_scope = targetScope,
                    target_category = if (targetScope == "Category") targetCategory else null,
                    cost = costPerPig,
                    notes = notes,
                    disease_name = diseaseName,
                    age_weeks = ageWeeks,
                    weight_kg = weightKg,
                    repeat_interval_days = repeatIntervalDays
                )
            )
        }

        // Schedule a repeat-dose alert if requested.
        // Alert surfaces 7 days before the due date so the farmer has time to prepare.
        if (repeatIntervalDays > 0 && resolvedTargetIds.isNotEmpty()) {
            val dueDate   = now + repeatIntervalDays.toLong() * 24 * 60 * 60 * 1000L
            val alertDate = dueDate - 7 * 24 * 60 * 60 * 1000L   // 7-day advance warning
            val scopeLabel = when (targetScope) {
                "Single Pig" -> {
                    val pigTag = targetPigId?.let { pigDao.getPigById(it)?.tag_number }
                    if (pigTag != null) "Pig #$pigTag" else "Pig #${targetPigId ?: "?"}"
                }
                "Selected Pigs" -> "${resolvedTargetIds.size} selected pig(s)"
                "Category"   -> targetCategory ?: "Category"
                else         -> "Full Herd"
            }
            val dateFmt = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault())
            alertDao.insertAlert(
                AlertEntity(
                    type = type,
                    priority = "High",
                    related_pig_id = if (resolvedTargetIds.size == 1) resolvedTargetIds.first() else null,
                    message = "Repeat $type due ${dateFmt.format(java.util.Date(dueDate))}: $product ($dosage) for $scopeLabel",
                    created_date = alertDate,   // surfaces 7 days before due date
                    status = "Active"
                )
            )
        }
        // Log financial expense for health event
        if (cost > 0.0) {
            expenseDao.insertExpense(
                ExpenseEntity(
                    category = "Health & Vet",
                    amount = cost,
                    date = now,
                    target_scope = targetScope,
                    target_id = when (targetScope) {
                        "Category" -> targetCategory
                        "Selected Pigs" -> "${resolvedTargetIds.size} pigs"
                        "Single Pig" -> targetPigId?.toString()
                        else -> "Herd"
                    } ?: "Herd",
                    payee = vetName.ifBlank { "Veterinary Supplier" },
                    notes = "$type - $product ($dosage)"
                )
            )
        }
    }

    // Expense Logging & Editing
    suspend fun logExpense(expense: ExpenseEntity) = expenseDao.insertExpense(expense)
    suspend fun updateExpense(expense: ExpenseEntity) = expenseDao.updateExpense(expense)

    // Complete Sale Recording with Buyer Details
    suspend fun recordSaleWithBuyer(
        buyerName: String,
        buyerPhone: String,
        buyerEmail: String?,
        buyerLocation: String?,
        buyerType: String,
        pigIds: List<Long>,
        totalWeightKg: Double,
        pricePerKg: Double,
        paymentStatus: String
    ): Long {
        val now = System.currentTimeMillis()
        val totalAmount = totalWeightKg * pricePerKg

        // 1. Create or Find Buyer
        val existingBuyers = marketDao.getAllBuyersSync()
        var buyerId = existingBuyers.find { it.phone == buyerPhone || it.name.equals(buyerName, true) }?.id
        if (buyerId == null) {
            buyerId = marketDao.insertBuyer(
                BuyerEntity(
                    name = buyerName,
                    phone = buyerPhone,
                    email = buyerEmail,
                    location = buyerLocation,
                    type = buyerType
                )
            )
        }

        // 2. Insert Sale
        val pigIdsJson = pigIds.joinToString(prefix = "[", postfix = "]")
        val saleId = marketDao.insertSale(
            SaleEntity(
                buyer_id = buyerId,
                date = now,
                pig_ids_json = pigIdsJson,
                total_weight = totalWeightKg,
                price_per_kg = pricePerKg,
                total_amount = totalAmount,
                payment_status = paymentStatus
            )
        )

        // 3. Update Pigs status to "Sold"
        for (pigId in pigIds) {
            pigDao.updatePigStatus(pigId, "Sold")
        }

        return saleId
    }

    // Feed Formulation Saving
    suspend fun saveFeedFormula(name: String, stageId: Long?, ingredientsJson: String, costPerKg: Double): Long {
        return feedDao.insertFormula(
            FeedFormulaEntity(
                name = name,
                stage_id = stageId,
                ingredients_json = ingredientsJson,
                cost_per_kg = costPerKg
            )
        )
    }

    // Withdrawal & Safety Check
    suspend fun isPigWithdrawalActive(pigId: Long): Boolean = WithdrawalTracker.isWithdrawalActive(pigId, healthDao)

    // Outbreak Trigger Check
    suspend fun runOutbreakCheck(): List<Long> = OutbreakDetector.detectOutbreaks(healthDao)

    // Promotion Execution
    suspend fun promotePig(pigId: Long, newStageId: Long, newPenId: Long?) = promotionEngine.promotePig(pigId, newStageId, newPenId)
    suspend fun undoPromotion(historyId: Long) = promotionEngine.undoPromotion(historyId)

    // Seed Demo Data cleanly into empty database so demo IDs never collide with real herd records
    suspend fun seedDemoData() {
        resetFarmData()
        com.phms.app.data.seed.DemoDataSeeder.seedDatabase(db)
    }

    // Reset Farm Data (clears ALL user herd/feed/health/breeding/market/finance records; preserves growth stages)
    suspend fun resetFarmData() = withContext(Dispatchers.IO) {
        db.withTransaction {
            pigDao.deleteAllWeightRecords()
            feedDao.deleteAllFeedingLogs()
            feedDao.deleteAllFeedPurchases()
            feedDao.deleteAllIngredients()
            feedDao.deleteAllFormulas()
            mixedBatchDao.deleteAllMixedBatches()
            healthDao.deleteAllHealthEvents()
            healthDao.deleteAllSymptoms()
            healthDao.deleteAllQuarantines()
            breedingDao.deleteAllBreedingEvents()
            breedingDao.deleteAllPregnancies()
            breedingDao.deleteAllFarrowingRecords()
            breedingDao.deleteAllWeaningRecords()
            breedingDao.deleteAllGiltHeatRecords()
            marketDao.deleteAllSales()
            marketDao.deleteAllBuyers()
            expenseDao.deleteAllExpenses()
            alertDao.deleteAllAlerts()
            growthStageDao.deleteAllStageHistory()
            growthStageDao.deleteAllOccupancyHistory()
            growthStageDao.deleteAllGrowthTargets()
            pigDao.deleteAllPigs()
            batchDao.deleteAllBatches()
            penDao.deleteAllPens()
            if (growthStageDao.getAllStagesSync().isEmpty()) {
                growthStageDao.insertStages(com.phms.app.domain.calculator.FeedCalculator.DEFAULT_STAGES)
            }
        }
    }

    // Community Buyers Directory
    fun getCommunityBuyerPresets(): List<BuyerEntity> = listOf(
        BuyerEntity(name = "Kitale Quality Butchery", phone = "+254712345678", type = "Butchery", county = "Trans Nzoia", sub_county = "Kitale", notes = "Regular buyer of 90kg+ finishers. Mon-Sat.", is_community = true),
        BuyerEntity(name = "Western Meat Wholesalers", phone = "+254722987654", type = "Wholesaler", county = "Trans Nzoia", sub_county = "Kitale", notes = "Prefers Duroc crossbreds. Bulk orders only.", is_community = true),
        BuyerEntity(name = "Eldoret Pork Centre", phone = "+254733111222", type = "Butchery", county = "Uasin Gishu", sub_county = "Eldoret East", notes = "Accepts live & dressed pigs. Pays cash.", is_community = true),
        BuyerEntity(name = "Kakamega Pig Farmers Coop", phone = "+254711333444", type = "Cooperative", county = "Kakamega", sub_county = "Kakamega Central", notes = "Group buying  -  better prices for 5+ pigs.", is_community = true),
        BuyerEntity(name = "Kisumu Pork Traders Ltd", phone = "+254700456789", type = "Wholesaler", county = "Kisumu", sub_county = "Kisumu Central", notes = "Lakeside market. Weekly collection Fridays.", is_community = true),
        BuyerEntity(name = "Bungoma Meat Packers", phone = "+254721567890", type = "Processor", county = "Bungoma", sub_county = "Bungoma", notes = "Processes carcasses. Needs 80kg+ weight.", is_community = true),
        BuyerEntity(name = "Trans Nzoia Pork Dealers", phone = "+254700678901", type = "Wholesaler", county = "Trans Nzoia", sub_county = "Kiminini", notes = "Serves Kitale-Webuye route. Daily purchases.", is_community = true),
        BuyerEntity(name = "Nandi Butchery Supplies", phone = "+254722789012", type = "Butchery", county = "Nandi", sub_county = "Nandi Hills", notes = "Retail butchery. Buys 3-5 pigs per week.", is_community = true),
        BuyerEntity(name = "Siaya Hog Market", phone = "+254733890123", type = "Wholesaler", county = "Siaya", sub_county = "Ugenya", notes = "Saturday market only. Large volumes.", is_community = true),
        BuyerEntity(name = "Webuye Pork House", phone = "+254711901234", type = "Butchery", county = "Bungoma", sub_county = "Webuye West", notes = "Family-run. Good relationship price possible.", is_community = true),
        BuyerEntity(name = "Kitale Hotel & Pork Supplies", phone = "+254700123456", type = "Hotel Buyer", county = "Trans Nzoia", sub_county = "Kitale", notes = "Supplies restaurants. Prefers pork cuts.", is_community = true),
        BuyerEntity(name = "Eldoret Hotel Buyers Group", phone = "+254722234567", type = "Hotel Buyer", county = "Uasin Gishu", sub_county = "Eldoret East", notes = "Consortium of 8 hotels. Monthly contracts.", is_community = true),
        BuyerEntity(name = "Western Kenya Abattoir", phone = "+254733345678", type = "Slaughterhouse", county = "Kakamega", sub_county = "Shinyalu", notes = "Licensed abattoir. Accepts all breeds.", is_community = true),
        BuyerEntity(name = "Mumias Pork Dealers", phone = "+254711456789", type = "Wholesaler", county = "Kakamega", sub_county = "Mumias West", notes = "Sugarcane belt market. Good demand.", is_community = true),
        BuyerEntity(name = "Turbo Livestock Traders", phone = "+254721567891", type = "Wholesaler", county = "Uasin Gishu", sub_county = "Turbo", notes = "Highway market. Buys live pigs.", is_community = true),
        BuyerEntity(name = "Kimilili Pork Sellers", phone = "+254700678902", type = "Butchery", county = "Bungoma", sub_county = "Kimilili", notes = "Active on Tuesday and Friday market days.", is_community = true),
        BuyerEntity(name = "Webuye Open Market Buyers", phone = "+254722789013", type = "Wholesaler", county = "Bungoma", sub_county = "Webuye East", notes = "Thursday market. Competitive cash price.", is_community = true),
        BuyerEntity(name = "Vihiga Pork Supply Chain", phone = "+254700345678", type = "Wholesaler", county = "Vihiga", sub_county = "Emuhaya", notes = "Connects farms to Kisumu hotels.", is_community = true),
        BuyerEntity(name = "Uasin Gishu Hog Market", phone = "+254733456789", type = "Wholesale Market", county = "Uasin Gishu", sub_county = "Moiben", notes = "Large livestock auction. Monthly events.", is_community = true),
        BuyerEntity(name = "Nandi Hills Butchery Network", phone = "+254711567890", type = "Butchery", county = "Nandi", sub_county = "Nandi Hills", notes = "Network of 4 butcheries  -  consolidated orders.", is_community = true)
    )

    suspend fun seedCommunityBuyers() {
        val existingPhones = marketDao.getAllBuyersSync().map { it.phone }.toSet()
        val presets = getCommunityBuyerPresets()
        presets.filter { it.phone !in existingPhones }.forEach {
            marketDao.insertBuyer(it)
        }
    }

    suspend fun seedCommunityBuyersIfNeeded() {
        val existing = marketDao.getAllBuyersSync()
        if (existing.any { it.is_community }) return  // already seeded
        seedCommunityBuyers()
    }

    // Backup & Restore
    suspend fun exportBackup(
        context: Context,
        uri: Uri,
        settingsRepository: com.phms.app.data.repository.SettingsRepository? = null
    ): BackupResult {
        return BackupManager.exportToUri(context, db, uri, settingsRepository)
    }

    suspend fun importBackup(
        context: Context,
        uri: Uri,
        settingsRepository: com.phms.app.data.repository.SettingsRepository? = null
    ): BackupResult {
        return BackupManager.importFromUri(context, db, uri, settingsRepository)
    }
}

