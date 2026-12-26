package com.phms.app.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.phms.app.data.backup.BackupResult
import com.phms.app.data.local.entity.*
import com.phms.app.data.repository.FarmSettings
import com.phms.app.data.repository.PHMSRepository
import com.phms.app.data.repository.SettingsRepository
import com.phms.app.domain.calculator.PnLCalculator
import com.phms.app.domain.calculator.PnLSummary
import com.phms.app.domain.engine.AutoFeedingEngine
import com.phms.app.domain.engine.TodayFeedingStatus
import com.phms.app.domain.engine.WithdrawalTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class MainViewModel(
    val repository: PHMSRepository,
    val settingsRepository: SettingsRepository,
    private val appContext: Context? = null
) : ViewModel() {

    val activePigs: StateFlow<List<PigEntity>> = repository.allActivePigs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pens: StateFlow<List<PenEntity>> = repository.allPens
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val batches: StateFlow<List<BatchEntity>> = repository.allBatches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stages: StateFlow<List<GrowthStageEntity>> = repository.allStages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeAlerts: StateFlow<List<AlertEntity>> = repository.activeAlerts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val criticalAlerts: StateFlow<List<AlertEntity>> = repository.criticalAlerts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // All pigs (including Dead/Sold) for mortality stats
    val allPigs: StateFlow<List<PigEntity>> = repository.pigDao.getAllPigs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ALL alerts (including future-dated) for schedule display
    val allAlerts: StateFlow<List<AlertEntity>> = repository.alertDao.getAllAlerts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val feedIngredients: StateFlow<List<FeedIngredientEntity>> =
        repository.feedDao.getAllIngredients()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mixedBatches: StateFlow<List<MixedBatchEntity>> = repository.allMixedBatches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val availableMixedBatches: StateFlow<List<MixedBatchEntity>> = repository.availableMixedBatches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sales: StateFlow<List<SaleEntity>> = repository.marketDao.getAllSales()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val buyers: StateFlow<List<BuyerEntity>> = repository.marketDao.getAllBuyers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val farmSettings: StateFlow<FarmSettings> = settingsRepository.settings

    val isOnboarded: StateFlow<Boolean> = farmSettings
        .map { it.isOnboarded }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.get().isOnboarded)

    private val _appUpdateInfo = MutableStateFlow(com.phms.app.data.updater.AppUpdateInfo())
    val appUpdateInfo: StateFlow<com.phms.app.data.updater.AppUpdateInfo> = _appUpdateInfo.asStateFlow()

    // Auto Daily Feeding status
    private val _todayFeedingStatus = MutableStateFlow<TodayFeedingStatus?>(null)
    val todayFeedingStatus: StateFlow<TodayFeedingStatus?> = _todayFeedingStatus.asStateFlow()

    init {
        checkForAppUpdates()
        catchUpAutoFeedingIfEnabled()
        checkAndWipeTestBuyers()
    }

    private fun checkAndWipeTestBuyers() {
        viewModelScope.launch(Dispatchers.IO) {
            if (!settingsRepository.hasWipedTestBuyers()) {
                repository.marketDao.deleteAllBuyers()
                com.phms.app.data.remote.FirestoreBuyerSync.clearCloudSharedBuyers()
                settingsRepository.setWipedTestBuyers()
            }
        }
    }

    fun syncBuyersFromCloud() {
        viewModelScope.launch(Dispatchers.IO) {
            com.phms.app.data.remote.FirestoreBuyerSync.syncFromCloud(repository.marketDao)
        }
    }

    fun checkForAppUpdates() {
        viewModelScope.launch(Dispatchers.IO) {
            _appUpdateInfo.value = _appUpdateInfo.value.copy(isChecking = true)
            val info = com.phms.app.data.updater.GitHubUpdateChecker.checkForUpdates()
            _appUpdateInfo.value = info
        }
    }

    fun loadTodayFeedingStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            _todayFeedingStatus.value = AutoFeedingEngine.getTodayFeedingStatus(
                feedDao = repository.feedDao,
                pigDao = repository.pigDao,
                growthStageDao = repository.growthStageDao,
                breedingDao = repository.breedingDao,
                mixedBatchDao = repository.mixedBatchDao
            )
        }
    }

    fun catchUpAutoFeedingIfEnabled() {
        viewModelScope.launch(Dispatchers.IO) {
            // Snap any tiny floating-point dust (0 < remaining_kg <= 0.01) to exact 0.0
            repository.mixedBatchDao.getAllMixedBatchesSync()
                .filter { it.remaining_kg > 0.0 && it.remaining_kg <= 0.01 }
                .forEach { repository.mixedBatchDao.updateMixedBatch(it.copy(remaining_kg = 0.0)) }

            val currentSettings = settingsRepository.get()
            if (currentSettings.autoFeedingEnabled) {
                val handledDayMs = AutoFeedingEngine.catchUpMissedAutoFeedings(
                    pigDao = repository.pigDao,
                    feedDao = repository.feedDao,
                    growthStageDao = repository.growthStageDao,
                    breedingDao = repository.breedingDao,
                    alertDao = repository.alertDao,
                    mixedBatchDao = repository.mixedBatchDao,
                    lastAutoFeedDateMs = currentSettings.lastAutoFeedDateMs,
                    nowMs = System.currentTimeMillis()
                )
                if (handledDayMs > currentSettings.lastAutoFeedDateMs) {
                    settingsRepository.save(settingsRepository.get().copy(lastAutoFeedDateMs = handledDayMs))
                }
            }
            loadTodayFeedingStatus()
            loadPnL()
            appContext?.let { ctx ->
                com.phms.app.notifications.FarmNotificationHelper.evaluateAndNotifyCriticalAlerts(
                    context = ctx,
                    db = repository.db,
                    settings = settingsRepository.get()
                )
            }
        }
    }

    fun checkCriticalNotifications(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            com.phms.app.notifications.FarmNotificationHelper.evaluateAndNotifyCriticalAlerts(
                context = context,
                db = repository.db,
                settings = settingsRepository.get()
            )
        }
    }

    fun triggerManualDailyFeeding() {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            AutoFeedingEngine.executeDailyFeeding(
                pigDao = repository.pigDao,
                feedDao = repository.feedDao,
                growthStageDao = repository.growthStageDao,
                breedingDao = repository.breedingDao,
                alertDao = repository.alertDao,
                mixedBatchDao = repository.mixedBatchDao,
                currentTimeMs = now,
                isManualTrigger = true
            )
            val todayMidnight = AutoFeedingEngine.dayStartMs(now)
            val cur = settingsRepository.get()
            if (todayMidnight > cur.lastAutoFeedDateMs) {
                settingsRepository.save(cur.copy(lastAutoFeedDateMs = todayMidnight))
            }
            loadTodayFeedingStatus()
            loadPnL()
            appContext?.let { checkCriticalNotifications(it) }
        }
    }

    fun triggerBacklogFeeding(targetDateMs: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            AutoFeedingEngine.executeBacklogFeeding(
                pigDao = repository.pigDao,
                feedDao = repository.feedDao,
                growthStageDao = repository.growthStageDao,
                breedingDao = repository.breedingDao,
                alertDao = repository.alertDao,
                mixedBatchDao = repository.mixedBatchDao,
                targetDateMs = targetDateMs
            )
            loadTodayFeedingStatus()
            loadPnL()
            appContext?.let { checkCriticalNotifications(it) }
        }
    }

    fun resyncUnlinkedDailyLogs(onComplete: (Int) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val fixed = AutoFeedingEngine.resyncUnlinkedDailyLogs(
                pigDao = repository.pigDao,
                feedDao = repository.feedDao,
                growthStageDao = repository.growthStageDao,
                breedingDao = repository.breedingDao,
                alertDao = repository.alertDao,
                mixedBatchDao = repository.mixedBatchDao
            )
            loadTodayFeedingStatus()
            loadPnL()
            appContext?.let { checkCriticalNotifications(it) }
            withContext(Dispatchers.Main) {
                onComplete(fixed)
            }
        }
    }

    fun adjustMixedBatchStock(batchId: Long, newRemainingKg: Double, newCostPerKg: Double? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.adjustMixedBatchStock(batchId, newRemainingKg, newCostPerKg)
            loadTodayFeedingStatus()
            loadPnL()
            appContext?.let { checkCriticalNotifications(it) }
        }
    }

    private val _pnlWindowDays = MutableStateFlow<Int?>(null)
    val pnlWindowDays: StateFlow<Int?> = _pnlWindowDays.asStateFlow()

    private val _pnlSummary = MutableStateFlow<PnLSummary?>(null)
    val pnlSummary: StateFlow<PnLSummary?> = _pnlSummary.asStateFlow()

    // Selected pig for detail view
    private val _selectedPig = MutableStateFlow<PigEntity?>(null)
    val selectedPig: StateFlow<PigEntity?> = _selectedPig.asStateFlow()

    private val _selectedPigWeights = MutableStateFlow<List<WeightRecordEntity>>(emptyList())
    val selectedPigWeights: StateFlow<List<WeightRecordEntity>> = _selectedPigWeights.asStateFlow()

    private val _selectedPigHealth = MutableStateFlow<List<HealthEventEntity>>(emptyList())
    val selectedPigHealth: StateFlow<List<HealthEventEntity>> = _selectedPigHealth.asStateFlow()

    private val _selectedPigStageHistory = MutableStateFlow<List<PigStageHistoryEntity>>(emptyList())
    val selectedPigStageHistory: StateFlow<List<PigStageHistoryEntity>> = _selectedPigStageHistory.asStateFlow()

    // Breeding flows
    val activePregnancies: StateFlow<List<PregnancyEntity>> = repository.breedingDao.getActivePregnancies()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _farrowingRecords = MutableStateFlow<List<FarrowingRecordEntity>>(emptyList())
    val farrowingRecords: StateFlow<List<FarrowingRecordEntity>> = _farrowingRecords.asStateFlow()

    private val _isWithdrawalActive = MutableStateFlow(false)
    val isWithdrawalActive: StateFlow<Boolean> = _isWithdrawalActive.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureDefaultGrowthStages()
            repository.syncMissingPigPurchaseExpensesIfNeeded()
        }
        syncProcuredFeedPurchasesIfNeeded()
        loadPnL()
        loadFarrowingRecords()
    }

    fun syncProcuredFeedPurchasesIfNeeded() {
        viewModelScope.launch(Dispatchers.IO) {
            val allIngredients = repository.feedDao.getAllIngredientsSync()
            val allPurchases = repository.feedDao.getAllFeedPurchasesSync()
            val now = System.currentTimeMillis()
            var changed = false

            for (ing in allIngredients) {
                if (ing.stock_kg > 0.0 && ing.cost_per_kg > 0.0) {
                    val ingPurchases = allPurchases.filter { it.ingredient_id == ing.id }
                    val totalPurchasedCost = ingPurchases.sumOf { it.total_cost }
                    if (ingPurchases.isEmpty() || totalPurchasedCost <= 0.0) {
                        val cost = ing.stock_kg * ing.cost_per_kg
                        val purchaseDate = now - TimeUnit.DAYS.toMillis(1)
                        repository.feedDao.insertPurchase(
                            FeedPurchaseEntity(
                                ingredient_id = ing.id,
                                date = purchaseDate,
                                quantity_kg = ing.stock_kg,
                                total_cost = cost
                            )
                        )
                        repository.logExpense(
                            ExpenseEntity(
                                category = "Feed",
                                amount = cost,
                                date = purchaseDate,
                                target_scope = "Herd",
                                payee = ing.brand_name ?: ing.name,
                                notes = "Procurement: ${ing.name} (${ing.stock_kg.toInt()}kg @ KSh ${ing.cost_per_kg}/kg)"
                            )
                        )
                        changed = true
                    }
                }
            }

            val allBatches = repository.mixedBatchDao.getAllMixedBatchesSync()
            for (batch in allBatches) {
                // Only external pre-mixed batches ("[]") lack underlying ingredient procurement purchases
                val isPreMixedExternal = batch.ingredients_used_json.trim() == "[]" || batch.ingredients_used_json.isBlank()
                if (isPreMixedExternal && batch.total_kg > 0.0 && batch.cost_per_kg > 0.0) {
                    val batchCost = if (batch.total_cost > 0.0) batch.total_cost else (batch.total_kg * batch.cost_per_kg)
                    val matchingBatchPurchase = allPurchases.any {
                        it.ingredient_id == 0L && kotlin.math.abs(it.quantity_kg - batch.total_kg) < 0.05 && kotlin.math.abs(it.total_cost - batchCost) < 1.0
                    }
                    if (!matchingBatchPurchase) {
                        repository.feedDao.insertPurchase(
                            FeedPurchaseEntity(
                                ingredient_id = 0L,
                                date = batch.created_date,
                                quantity_kg = batch.total_kg,
                                total_cost = batchCost
                            )
                        )
                        changed = true
                    }
                }
            }

            if (changed) {
                loadPnL()
            }
        }
    }

    fun setDashboardPnLWindow(days: Int?) {
        _pnlWindowDays.value = days
        val from = if (days == null) 0L else (System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days.toLong()))
        loadPnL(startDateMs = from)
    }

    fun loadPnL(startDateMs: Long? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val windowDays = _pnlWindowDays.value
            val from = startDateMs ?: if (windowDays == null) 0L else (now - TimeUnit.DAYS.toMillis(windowDays.toLong()))
            _pnlSummary.value = PnLCalculator.computePnL(
                startDateMs = from,
                feedDao = repository.feedDao,
                healthDao = repository.healthDao,
                marketDao = repository.marketDao,
                pigDao = repository.pigDao,
                expenseDao = repository.expenseDao,
                endDateMs = Long.MAX_VALUE
            )
        }
    }

    fun selectPig(pigId: Long) {
        viewModelScope.launch {
            val pig = repository.pigDao.getPigById(pigId)
            _selectedPig.value = pig
            pig?.let {
                _selectedPigWeights.value = repository.pigDao.getWeightsForPigSync(pigId)
                _selectedPigHealth.value = repository.healthDao.getEventsForPigSync(pigId)
                _isWithdrawalActive.value = WithdrawalTracker.isWithdrawalActive(pigId, repository.healthDao)
                // Fixed: use first() for a one-shot snapshot instead of an infinite collect
                _selectedPigStageHistory.value = repository.growthStageDao.getStageHistoryForPig(pigId).first()
            }
        }
    }

    suspend fun getLatestWeightForPig(pigId: Long): Double? {
        return repository.pigDao.getWeightsForPigSync(pigId).firstOrNull()?.weight_kg
    }

    fun logBreedingServiceEvent(sowId: Long, boarId: Long?, serviceType: String, notes: String = "") {
        viewModelScope.launch {
            val sow = repository.pigDao.getPigById(sowId)
            if (sow != null) {
                val matingDate = System.currentTimeMillis()
                val expectedFarrowingDate = matingDate + TimeUnit.DAYS.toMillis(114)
                
                // Record breeding event
                repository.breedingDao.insertBreedingEvent(
                    BreedingEventEntity(
                        sow_id = sow.id,
                        boar_id = boarId,
                        date = matingDate,
                        type = serviceType,
                        notes = notes
                    )
                )

                // Record pregnancy
                repository.breedingDao.insertPregnancy(
                    PregnancyEntity(
                        sow_id = sow.id,
                        insemination_date = matingDate,
                        expected_farrowing_date = expectedFarrowingDate,
                        status = "Active"
                    )
                )

                // Log health/vet event
                repository.healthDao.insertHealthEvent(
                    HealthEventEntity(
                        pig_id = sow.id,
                        date = matingDate,
                        type = "Breeding Serviced",
                        product = serviceType,
                        dosage = "N/A",
                        route = "N/A",
                        cost = 0.0,
                        vet_name = "Farm Manager",
                        target_scope = "Single Pig",
                        notes = "Serviced Sow #${sow.tag_number}. Expected farrowing: ${java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(expectedFarrowingDate))}",
                        disease_name = "Breeding ($serviceType)"
                    )
                )

                // Insert 114-day farrowing alert
                repository.alertDao.insertAlert(
                    AlertEntity(
                        type = "Farrowing Expected",
                        priority = "High",
                        related_pig_id = sow.id,
                        message = "Farrowing Due for Sow #${sow.tag_number} on ${java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(expectedFarrowingDate))} (114-day gestation).",
                        created_date = matingDate
                    )
                )
            }
        }
    }

    fun saveFarmSettings(settings: FarmSettings) {
        settingsRepository.save(settings)
    }

    fun seedDemoData(onComplete: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                savePreDemoSafetySnapshotIfNeeded()
                repository.seedDemoData()
            }
            loadTodayFeedingStatus()
            loadPnL()
            loadFarrowingRecords()
            onComplete()
        }
    }

    val expenses: StateFlow<List<ExpenseEntity>> = repository.allExpenses
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val formulas: StateFlow<List<FeedFormulaEntity>> = repository.allFormulas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allHealthEvents: StateFlow<List<HealthEventEntity>> = repository.allHealthEvents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val feedingLogs: StateFlow<List<FeedingLogEntity>> = repository.allFeedingLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setOnboarded(onboarded: Boolean) {
        settingsRepository.setOnboarded(onboarded)
    }

    fun addFeedIngredient(
        name: String, stockKg: Double, costPerKg: Double, reorderLevel: Double,
        type: String = "Raw Ingredient", brandName: String? = null, bagSizeKg: Double? = null, pricePerBag: Double? = null,
        stageCategory: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val newId = repository.feedDao.insertIngredient(
                FeedIngredientEntity(
                    name = name, stock_kg = stockKg, cost_per_kg = costPerKg, reorder_level = reorderLevel,
                    type = type, brand_name = brandName, bag_size_kg = bagSizeKg, price_per_bag = pricePerBag,
                    stage_category = stageCategory
                )
            )
            val now = System.currentTimeMillis()
            val totalCost = if (type == "Commercial Premix" && (pricePerBag ?: 0.0) > 0.0) {
                val bags = if (bagSizeKg != null && bagSizeKg > 0) stockKg / bagSizeKg else 1.0
                bags * (pricePerBag ?: 0.0)
            } else {
                stockKg * costPerKg
            }

            if (stockKg > 0.0 && totalCost > 0.0) {
                repository.feedDao.insertPurchase(
                    FeedPurchaseEntity(
                        ingredient_id = newId,
                        date = now,
                        quantity_kg = stockKg,
                        total_cost = totalCost
                    )
                )
                repository.logExpense(
                    ExpenseEntity(
                        category = "Feed",
                        amount = totalCost,
                        date = now,
                        target_scope = "Herd",
                        payee = brandName ?: name,
                        notes = "Procurement: $name (${stockKg.toInt()}kg @ KSh ${costPerKg}/kg)"
                    )
                )
            }
            loadPnL()
        }
    }

    fun deleteFeedingLog(logId: Long) {
        viewModelScope.launch {
            repository.deleteFeedingLog(logId)
            loadPnL()
            loadTodayFeedingStatus()
        }
    }

    fun clearFeedData(
        clearLogs: Boolean = true,
        clearBatches: Boolean = true,
        clearIngredients: Boolean = false,
        clearPurchases: Boolean = false
    ) {
        viewModelScope.launch {
            repository.clearFeedData(clearLogs, clearBatches, clearIngredients, clearPurchases)
            if (clearLogs) {
                // Reset catch-up anchor so cleared log history isn't silently recreated
                val todayMidnight = AutoFeedingEngine.dayStartMs(System.currentTimeMillis())
                settingsRepository.save(settingsRepository.get().copy(lastAutoFeedDateMs = todayMidnight))
            }
            loadPnL()
            loadTodayFeedingStatus()
        }
    }

    fun logFeedingAndDeductStock(
        penId: Long? = null,
        batchId: Long? = null,
        pigId: Long? = null,
        ingredientId: Long? = null,
        feedingTime: String = "Morning",
        feedType: String = "Formula Ration",
        quantityPerPigKg: Double = 1.0,
        numPigs: Int = 1,
        targetScope: String = "Full Herd",
        category: String? = null,
        mixedBatchId: Long? = null,
        notes: String? = null,
        date: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            repository.logFeedingAndDeductStock(
                penId = penId,
                batchId = batchId,
                pigId = pigId,
                ingredientId = ingredientId,
                feedingTime = feedingTime,
                feedType = feedType,
                quantityPerPigKg = quantityPerPigKg,
                numPigs = numPigs,
                targetScope = targetScope,
                category = category,
                mixedBatchId = mixedBatchId,
                notes = notes,
                date = date
            )
            loadPnL()
            loadTodayFeedingStatus()
            appContext?.let { checkCriticalNotifications(it) }
        }
    }

    fun mixBatch(
        formulaName: String,
        totalBatchKg: Double,
        items: List<PHMSRepository.IngredientMixItem>,
        batchLabel: String? = null,
        onComplete: (batchId: Long) -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = repository.mixBatch(formulaName, totalBatchKg, items, batchLabel)
            loadPnL()
            appContext?.let { checkCriticalNotifications(it) }
            withContext(Dispatchers.Main) {
                onComplete(id)
            }
        }
    }

    fun registerPreMixedBatch(
        name: String,
        formulaName: String,
        totalKg: Double,
        costPerKg: Double,
        notes: String? = null,
        onComplete: (batchId: Long) -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = repository.registerPreMixedBatch(name, formulaName, totalKg, costPerKg, notes)
            loadPnL()
            appContext?.let { checkCriticalNotifications(it) }
            withContext(Dispatchers.Main) {
                onComplete(id)
            }
        }
    }

    fun deleteMixedBatch(batchId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteMixedBatch(batchId)
            loadPnL()
        }
    }

    fun addAdditiveToMixedBatch(
        batchId: Long,
        additiveName: String,
        addedKg: Double,
        addedCost: Double,
        deductIngredientId: Long? = null,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addAdditiveToMixedBatch(batchId, additiveName, addedKg, addedCost, deductIngredientId)
            loadPnL()
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    fun addAdditiveToIngredient(
        ingredientId: Long,
        additiveName: String,
        addedKg: Double,
        addedCost: Double,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addAdditiveToIngredient(ingredientId, additiveName, addedKg, addedCost)
            loadPnL()
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }

    fun addPig(
        tag: String, breed: String, sex: String, source: String,
        penId: Long?, batchId: Long?, stageId: Long,
        birthDateMs: Long = System.currentTimeMillis(),
        photoPath: String? = null,
        originFarm: String? = null, sellerContact: String? = null,
        purchasePrice: Double? = null, transportCost: Double? = null,
        damId: Long? = null, sireId: Long? = null,
        initialWeightKg: Double? = null
    ) {
        viewModelScope.launch {
            val newId = repository.savePig(
                PigEntity(
                    tag_number = tag, breed = breed, sex = sex,
                    birth_date = birthDateMs, source = source,
                    pen_id = penId, batch_id = batchId,
                    current_stage_id = stageId, status = "Active",
                    photo_path = photoPath,
                    origin_farm = originFarm, seller_contact = sellerContact,
                    purchase_price = purchasePrice, transport_cost = transportCost,
                    dam_id = damId, sire_id = sireId
                )
            )
            if (initialWeightKg != null && initialWeightKg > 0.0) {
                repository.addWeightRecord(newId, initialWeightKg)
            }
            loadPnL()
        }
    }

    fun updatePig(pig: PigEntity) {
        viewModelScope.launch {
            repository.updatePigWithExpenses(pig)
            _selectedPig.value = pig
            loadPnL()
        }
    }

    fun logWeight(pigId: Long, weightKg: Double) {
        viewModelScope.launch {
            repository.addWeightRecord(pigId, weightKg)
            _selectedPigWeights.value = repository.pigDao.getWeightsForPigSync(pigId)
            selectPig(pigId) // Refresh selected pig details (e.g. auto stage promotion)
        }
    }

    fun promotePig(pigId: Long, newStageId: Long, newPenId: Long?) {
        viewModelScope.launch { repository.promotePig(pigId, newStageId, newPenId) }
    }

    fun createPen(name: String, capacity: Int, notes: String? = null) {
        viewModelScope.launch {
            repository.penDao.insertPen(
                PenEntity(name = name, capacity = capacity, notes = notes)
            )
        }
    }

    fun assignPigToPen(pigId: Long, penId: Long?) {
        viewModelScope.launch {
            val pig = repository.pigDao.getPigById(pigId)
            if (pig != null) {
                repository.pigDao.updatePig(pig.copy(pen_id = penId))
            }
        }
    }

    fun markAlertDone(alertId: Long) {
        viewModelScope.launch { repository.alertDao.markAlertDone(alertId) }
    }

    // ── FEED INVENTORY ACTIONS ─────────────────────────────────────────────
    fun restockIngredient(ingredientId: Long, addedKg: Double, totalCost: Double) {
        viewModelScope.launch(Dispatchers.IO) {
            val ing = repository.feedDao.getIngredientById(ingredientId)
            val effectiveCost = if (totalCost > 0.0) totalCost else (addedKg * (ing?.cost_per_kg ?: 0.0))
            if (ing != null && addedKg > 0.0) {
                val oldStock = ing.stock_kg.coerceAtLeast(0.0)
                val newStock = oldStock + addedKg
                val newCostPerKg = if (newStock > 0.0 && effectiveCost > 0.0) {
                    ((oldStock * ing.cost_per_kg) + effectiveCost) / newStock
                } else {
                    ing.cost_per_kg
                }
                repository.feedDao.updateIngredient(
                    ing.copy(
                        stock_kg = newStock,
                        cost_per_kg = newCostPerKg
                    )
                )
            } else {
                repository.feedDao.addStock(ingredientId, addedKg)
            }
            repository.feedDao.insertPurchase(
                FeedPurchaseEntity(
                    ingredient_id = ingredientId,
                    date = System.currentTimeMillis(),
                    quantity_kg = addedKg,
                    total_cost = effectiveCost
                )
            )
            if (effectiveCost > 0.0) {
                repository.logExpense(
                    ExpenseEntity(
                        category = "Feed",
                        amount = effectiveCost,
                        date = System.currentTimeMillis(),
                        target_scope = "Herd",
                        payee = ing?.brand_name ?: "Feed Supplier",
                        notes = "Restock: ${ing?.name ?: "Ingredient"} +${addedKg}kg"
                    )
                )
            }
            loadPnL()
        }
    }

    fun updateIngredientPrice(ingredientId: Long, newCostPerKg: Double, newPricePerBag: Double?) {
        viewModelScope.launch(Dispatchers.IO) {
            val ing = repository.feedDao.getIngredientById(ingredientId) ?: return@launch
            repository.feedDao.updateIngredient(
                ing.copy(
                    cost_per_kg = newCostPerKg,
                    price_per_bag = newPricePerBag ?: ing.price_per_bag
                )
            )
        }
    }

    fun updateFeedIngredient(ingredient: FeedIngredientEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val oldIng = repository.feedDao.getIngredientById(ingredient.id)
            repository.feedDao.updateIngredient(ingredient)
            if (oldIng != null && ingredient.stock_kg > oldIng.stock_kg) {
                val addedKg = ingredient.stock_kg - oldIng.stock_kg
                val addedCost = addedKg * ingredient.cost_per_kg
                if (addedCost > 0.0) {
                    repository.feedDao.insertPurchase(
                        FeedPurchaseEntity(
                            ingredient_id = ingredient.id,
                            date = System.currentTimeMillis(),
                            quantity_kg = addedKg,
                            total_cost = addedCost
                        )
                    )
                    repository.logExpense(
                        ExpenseEntity(
                            category = "Feed",
                            amount = addedCost,
                            date = System.currentTimeMillis(),
                            target_scope = "Herd",
                            payee = ingredient.brand_name ?: "Feed Supplier",
                            notes = "Stock increase: ${ingredient.name} +${addedKg}kg"
                        )
                    )
                }
            }
            loadPnL()
        }
    }

    fun deleteFeedIngredient(ingredientId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.feedDao.deleteIngredientById(ingredientId)
            loadPnL()
        }
    }

    fun markPigStatus(pigId: Long, status: String) {
        viewModelScope.launch { repository.updatePigStatus(pigId, status) }
    }

    fun logGroupHealthEvent(
        targetScope: String, targetPigId: Long?, targetCategory: String?,
        type: String, product: String, dosage: String, cost: Double, vetName: String, notes: String?,
        withdrawalDays: Int = 0, diseaseName: String? = null, ageWeeks: Int? = null, weightKg: Double? = null,
        repeatIntervalDays: Int = 0, route: String? = null, targetPigIds: List<Long>? = null
    ) {
        viewModelScope.launch {
            repository.logHealthEvent(
                targetScope = targetScope,
                targetPigId = targetPigId,
                targetCategory = targetCategory,
                type = type,
                product = product,
                dosage = dosage,
                cost = cost,
                vetName = vetName,
                notes = notes,
                withdrawalDays = withdrawalDays,
                diseaseName = diseaseName,
                ageWeeks = ageWeeks,
                weightKg = weightKg,
                repeatIntervalDays = repeatIntervalDays,
                route = route,
                targetPigIds = targetPigIds
            )
            val refreshPigId = _selectedPig.value?.id ?: targetPigId
            if (refreshPigId != null) {
                _selectedPigHealth.value = repository.healthDao.getEventsForPigSync(refreshPigId)
                _isWithdrawalActive.value = WithdrawalTracker.isWithdrawalActive(refreshPigId, repository.healthDao)
            }
            loadPnL()
            // Auto-resolve any vaccination alerts whose protocol is now up to date
            val curSettings = settingsRepository.get()
            if (curSettings.alertVaccination) {
                syncVaccinationAlertsNow()
            }
        }
    }

    private suspend fun syncVaccinationAlertsNow() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val active = repository.pigDao.getActivePigsSync()
        val pregs = repository.breedingDao.getActivePregnanciesSync()
        val events = repository.healthDao.getAllEventsSync()
        val report = com.phms.app.domain.engine.VaccinationEngine.evaluateHerd(active, pregs, events, now)
        val activeAlerts = repository.alertDao.getActiveAlertsSync(now).filter {
            it.status == "Active" && it.type.equals("Vaccination", ignoreCase = true)
        }
        for (summary in report.protocols) {
            if (summary.actionNeededCount == 0) {
                activeAlerts
                    .filter { it.message.contains(summary.protocol.shortName, ignoreCase = true) }
                    .forEach { repository.alertDao.markAlertDone(it.id) }
            }
        }
    }

    fun logExpense(
        category: String,
        amount: Double,
        scope: String,
        targetId: String?,
        payee: String,
        notes: String?,
        dateMs: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.logExpense(
                ExpenseEntity(
                    category = category,
                    amount = amount,
                    date = dateMs,
                    target_scope = scope,
                    target_id = targetId,
                    payee = payee,
                    notes = notes
                )
            )
            loadPnL()
        }
    }

    fun updateExpense(expense: ExpenseEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateExpense(expense)
            loadPnL()
        }
    }

    fun deleteExpense(expenseId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.expenseDao.deleteExpenseById(expenseId)
            loadPnL()
        }
    }

    fun recordSaleWithBuyer(
        buyerName: String, buyerPhone: String, buyerEmail: String?, buyerLocation: String?, buyerType: String,
        selectedPigIds: List<Long>, totalWeight: Double, pricePerKg: Double, paymentStatus: String
    ) {
        viewModelScope.launch {
            repository.recordSaleWithBuyer(
                buyerName = buyerName,
                buyerPhone = buyerPhone,
                buyerEmail = buyerEmail,
                buyerLocation = buyerLocation,
                buyerType = buyerType,
                pigIds = selectedPigIds,
                totalWeightKg = totalWeight,
                pricePerKg = pricePerKg,
                paymentStatus = paymentStatus
            )
            loadPnL()
        }
    }

    fun saveFeedFormula(name: String, stageId: Long?, ingredientsJson: String, costPerKg: Double) {
        viewModelScope.launch {
            repository.saveFeedFormula(name, stageId, ingredientsJson, costPerKg)
        }
    }

    fun addBuyer(
        name: String, phone: String, email: String? = null, location: String? = null,
        county: String? = null, subCounty: String? = null, ward: String? = null,
        type: String = "Wholesaler", notes: String = "",
        shareToAllFarmers: Boolean = false
    ) {
        viewModelScope.launch {
            val buyer = BuyerEntity(
                name = name, phone = phone, email = email, location = location,
                county = county, sub_county = subCounty, ward = ward,
                type = type, notes = notes,
                is_community = shareToAllFarmers  // mark as community if shared
            )
            repository.marketDao.insertBuyer(buyer)
            // If farmer wants to share — push to Firestore so ALL farmers see it
            if (shareToAllFarmers) {
                com.phms.app.data.remote.FirestoreBuyerSync.pushBuyerToCloud(buyer)
            }
        }
    }

    fun deleteBuyer(buyer: BuyerEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.marketDao.deleteBuyer(buyer)
            if (buyer.is_community) {
                com.phms.app.data.remote.FirestoreBuyerSync.deleteCloudBuyer(buyer.phone)
            }
        }
    }

    fun clearAllBuyers(wipeCloud: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.marketDao.deleteAllBuyers()
            if (wipeCloud) {
                com.phms.app.data.remote.FirestoreBuyerSync.clearCloudSharedBuyers()
            }
            settingsRepository.setWipedTestBuyers()
        }
    }

    val giltHeatRecords: StateFlow<List<GiltHeatRecordEntity>> = repository.breedingDao.getAllGiltHeatRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun recordGiltHeat(pigId: Long, standingHeat: Boolean, symptoms: String, notes: String?) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val nextHeatMs = now + (21L * 24 * 60 * 60 * 1000)
            repository.breedingDao.insertGiltHeatRecord(
                GiltHeatRecordEntity(
                    pig_id = pigId,
                    heat_date = now,
                    standing_heat_observed = standingHeat,
                    symptoms = symptoms,
                    next_heat_alert_date = nextHeatMs,
                    status = "Active",
                    notes = notes
                )
            )
            val pig = repository.pigDao.getPigById(pigId)
            repository.alertDao.insertAlert(
                AlertEntity(
                    type = "Heat Check",
                    priority = "High",
                    related_pig_id = pigId,
                    message = "Gilt #${pig?.tag_number ?: pigId} heat recorded. Next heat check due in 21 days.",
                    created_date = now
                )
            )
        }
    }

    fun recordGiltService(pigId: Long, boarId: Long?, serviceType: String, notes: String?) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            recordMating(pigId, boarId, serviceType, notes)
            val pig = repository.pigDao.getPigById(pigId)
            pig?.let {
                if (it.sex == "F") {
                    repository.pigDao.updatePig(it.copy(current_stage_id = 4)) // Promote to Breeding Sow stage
                }
            }
            val farrowingDateMs = now + (114L * 24 * 60 * 60 * 1000)
            repository.alertDao.insertAlert(
                AlertEntity(
                    type = "Farrowing",
                    priority = "Critical",
                    related_pig_id = pigId,
                    message = "Gilt #${pig?.tag_number ?: pigId} served. Expected Farrowing on ${java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(farrowingDateMs))}. Prepare pen on Day 110.",
                    created_date = now
                )
            )
        }
    }

    fun logSale(
        buyerId: Long, selectedPigIds: List<Long>,
        totalWeight: Double, pricePerKg: Double, paymentStatus: String
    ) {
        viewModelScope.launch {
            val totalAmount = totalWeight * pricePerKg
            repository.marketDao.insertSale(
                SaleEntity(
                    buyer_id = buyerId,
                    date = System.currentTimeMillis(),
                    pig_ids_json = selectedPigIds.toString(),
                    total_weight = totalWeight,
                    price_per_kg = pricePerKg,
                    total_amount = totalAmount,
                    payment_status = paymentStatus
                )
            )
            for (pId in selectedPigIds) {
                repository.updatePigStatus(pId, "Sold")
            }
            loadPnL()
        }
    }

    // ── Breeding & Reproduction ──────────────────────────────────────────────

    fun loadFarrowingRecords() {
        viewModelScope.launch(Dispatchers.IO) {
            _farrowingRecords.value = repository.breedingDao.getAllFarrowingRecordsSync()
        }
    }

    fun recordMating(sowId: Long, boarId: Long?, type: String, notes: String?) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.breedingDao.insertBreedingEvent(
                BreedingEventEntity(
                    sow_id = sowId,
                    boar_id = boarId,
                    date = now,
                    type = type,
                    notes = notes
                )
            )
            // Auto-create pregnancy (gestation = 114 days)
            val expectedFarrowing = now + (114L * 24 * 60 * 60 * 1000)
            // Only create if no active pregnancy for this sow
            if (repository.breedingDao.getActivePregnancyForSow(sowId) == null) {
                repository.breedingDao.insertPregnancy(
                    PregnancyEntity(
                        sow_id = sowId,
                        insemination_date = now,
                        expected_farrowing_date = expectedFarrowing,
                        status = "Active"
                    )
                )
            }
        }
    }

    fun recordFarrowing(
        sowId: Long, totalBorn: Int, bornAlive: Int,
        stillborn: Int, mummified: Int, avgBirthWeight: Double
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.breedingDao.insertFarrowingRecord(
                FarrowingRecordEntity(
                    sow_id = sowId,
                    farrowing_date = now,
                    total_born = totalBorn,
                    born_alive = bornAlive,
                    stillborn = stillborn,
                    mummified = mummified,
                    avg_birth_weight = avgBirthWeight
                )
            )
            // Mark active pregnancy as completed
            val pregnancy = repository.breedingDao.getActivePregnancyForSow(sowId)
            pregnancy?.let {
                repository.breedingDao.updatePregnancy(it.copy(status = "Completed"))
            }
            loadFarrowingRecords()
        }
    }

    fun recordWeaning(sowId: Long, pigletsWeaned: Int, avgWeaningWeight: Double) {
        viewModelScope.launch {
            repository.breedingDao.insertWeaningRecord(
                WeaningRecordEntity(
                    sow_id = sowId,
                    weaning_date = System.currentTimeMillis(),
                    piglets_weaned = pigletsWeaned,
                    avg_weaning_weight = avgWeaningWeight
                )
            )
        }
    }

    // --- GILT SERVICE & MORTALITY LOGGING ---
    fun logGiltServiceFromHealth(
        sowId: Long, boarId: Long?, serviceDateMs: Long = System.currentTimeMillis(), notes: String? = null
    ) {
        viewModelScope.launch {
            repository.logHealthEvent(
                targetScope = "Single Pig",
                targetPigId = sowId,
                targetCategory = null,
                type = "Gilt/Sow Serviced",
                product = if (boarId != null) "Natural Service (Boar #$boarId)" else "Artificial Insemination (AI)",
                dosage = "1 Dose",
                cost = 0.0,
                vetName = "Inseminator",
                notes = notes,
                withdrawalDays = 0,
                diseaseName = "Reproduction / Servicing"
            )
            repository.breedingDao.insertBreedingEvent(
                BreedingEventEntity(
                    sow_id = sowId,
                    boar_id = boarId,
                    date = serviceDateMs,
                    type = "Insemination",
                    notes = notes
                )
            )
            val expectedFarrow = serviceDateMs + TimeUnit.DAYS.toMillis(114)
            repository.breedingDao.insertPregnancy(
                PregnancyEntity(
                    sow_id = sowId,
                    insemination_date = serviceDateMs,
                    expected_farrowing_date = expectedFarrow,
                    status = "Active"
                )
            )
            val sow = repository.pigDao.getPigById(sowId)
            repository.alertDao.insertAlert(
                AlertEntity(
                    type = "Farrowing",
                    priority = "High",
                    related_pig_id = sowId,
                    message = "Sow #${sow?.tag_number ?: sowId} is due for farrowing on expected date.",
                    created_date = serviceDateMs,
                    status = "Active"
                )
            )
            loadPnL()
        }
    }

    fun logMortalityEvent(
        pigId: Long, diseaseName: String, ageWeeks: Int?, weightKg: Double?, notes: String?, cost: Double = 0.0
    ) {
        viewModelScope.launch {
            val pig = repository.pigDao.getPigById(pigId)
            repository.logHealthEvent(
                targetScope = "Single Pig",
                targetPigId = pigId,
                targetCategory = null,
                type = "Mortality / Death",
                product = "Culling / Death Record",
                dosage = "N/A",
                cost = cost,
                vetName = "Farm Admin",
                notes = notes,
                withdrawalDays = 0,
                diseaseName = diseaseName,
                ageWeeks = ageWeeks,
                weightKg = weightKg
            )
            repository.updatePigStatus(pigId, "Dead")
            repository.alertDao.insertAlert(
                AlertEntity(
                    type = "Mortality Spike",
                    priority = "Critical",
                    related_pig_id = pigId,
                    message = "Pig #${pig?.tag_number ?: pigId} died. Cause: $diseaseName",
                    created_date = System.currentTimeMillis(),
                    status = "Active"
                )
            )
            loadPnL()
        }
    }

    // --- COMPREHENSIVE REPORTS COMPUTATION ---
    private val _comprehensiveReport = MutableStateFlow<ComprehensiveReport?>(null)
    val comprehensiveReport: StateFlow<ComprehensiveReport?> = _comprehensiveReport.asStateFlow()

    fun loadComprehensiveReport(startMs: Long, endMs: Long = System.currentTimeMillis(), periodLabel: String = "Selected Period") {
        viewModelScope.launch {
            val pigs = repository.pigDao.getActivePigsSync()
            val allPigs = repository.pigDao.getAllPigs().first()
            val healthEvents = repository.healthDao.getAllEventsSync()
            val feedingLogs = repository.feedDao.getFeedingLogsSince(startMs)
            val farrowingRecords = repository.breedingDao.getAllFarrowingRecordsSync()
            val weaningRecords = repository.breedingDao.getAllWeaningRecordsSync()
            val pregnancies = repository.breedingDao.getActivePregnancies().first()

            val pnl = PnLCalculator.computePnL(
                startDateMs = startMs,
                feedDao = repository.feedDao,
                healthDao = repository.healthDao,
                marketDao = repository.marketDao,
                pigDao = repository.pigDao,
                expenseDao = repository.expenseDao,
                endDateMs = endMs
            )

            // Mutually exclusive herd breakdown matching GrowthStage IDs 1..8
            val piglets = pigs.count { it.current_stage_id == 1L }
            val weaners = pigs.count { it.current_stage_id == 2L }
            val growers = pigs.count { it.current_stage_id == 3L }
            val finishers = pigs.count { it.current_stage_id == 4L || it.current_stage_id == 5L }
            val sows = pigs.count { it.current_stage_id == 6L || (it.sex.equals("F", true) && it.current_stage_id > 8L) }
            val boars = pigs.count { it.current_stage_id == 7L || (it.sex.equals("M", true) && it.current_stage_id >= 6L) }
            val gilts = pigs.count { it.current_stage_id == 8L }

            val periodFarrowings = farrowingRecords.filter { it.farrowing_date in startMs..endMs }
            val bornAlive = periodFarrowings.sumOf { it.born_alive }
            val stillborn = periodFarrowings.sumOf { it.stillborn }
            val periodWeaning = weaningRecords.filter { it.weaning_date in startMs..endMs }
            val totalWeaned = periodWeaning.sumOf { it.piglets_weaned }

            val herdSummary = HerdReportSummary(
                totalActivePigs = pigs.size,
                pigletsCount = piglets,
                weanersCount = weaners,
                growersCount = growers,
                finishersCount = finishers,
                sowsCount = sows,
                giltsCount = gilts,
                boarsCount = boars,
                totalBornAliveInPeriod = bornAlive,
                totalStillbornInPeriod = stillborn,
                totalWeanedInPeriod = totalWeaned
            )

            // Health & Mortality
            val periodHealthEvents = healthEvents.filter { it.date in startMs..endMs }
            val deaths = periodHealthEvents.filter { it.type.contains("Mortality", true) || it.type.contains("Death", true) }
            val distinctDeadPigs = deaths.mapNotNull { it.pig_id }.distinct().size.coerceAtLeast(if (deaths.isEmpty()) 0 else 1)
            val mortalityRate = if (allPigs.isNotEmpty()) (distinctDeadPigs.toDouble() / allPigs.size.toDouble()) * 100.0 else 0.0
            val totalHealthCost = periodHealthEvents.sumOf { it.cost }
            val withdrawalActive = healthEvents
                .filter { it.withdrawal_days > 0 && (it.date + TimeUnit.DAYS.toMillis(it.withdrawal_days.toLong())) > endMs }
                .mapNotNull { it.pig_id }
                .distinct()
                .size

            val diseaseMap = mutableMapOf<String, Int>()
            periodHealthEvents.forEach { ev ->
                val disease = ev.disease_name ?: ev.type
                if (disease.isNotBlank()) {
                    diseaseMap[disease] = (diseaseMap[disease] ?: 0) + 1
                }
            }

            val healthSummary = HealthReportSummary(
                totalEventsCount = periodHealthEvents.size,
                totalDeathsCount = distinctDeadPigs,
                mortalityRatePct = mortalityRate,
                totalHealthCost = totalHealthCost,
                activeWithdrawalCount = withdrawalActive,
                diseaseBreakdown = diseaseMap
            )

            // Feed & Growth (FCR & ADG)
            // FeedingLogEntity.quantity_kg is ALREADY total kg consumed across num_pigs
            val periodLogs = feedingLogs.filter { it.date in startMs..endMs }
            val totalFeedKg = periodLogs.sumOf { it.quantity_kg }
            val allWeights = repository.pigDao.getAllWeightRecordsSync()

            val effectiveStartMs = if (startMs > 0L) {
                startMs
            } else {
                listOfNotNull(
                    periodLogs.minOfOrNull { it.date },
                    allWeights.minOfOrNull { it.date },
                    allPigs.minOfOrNull { it.birth_date }
                ).minOrNull() ?: endMs
            }
            val spanDays = maxOf(1.0, (endMs - effectiveStartMs).coerceAtLeast(0L) / 86_400_000.0)

            val activeAdgValues = pigs.mapNotNull { pig ->
                val pw = allWeights.filter { it.pig_id == pig.id }.sortedByDescending { it.date }
                when {
                    pw.size >= 2 -> {
                        val d = ((pw.first().date - pw.last().date) / 86_400_000.0).coerceAtLeast(1.0)
                        (pw.first().weight_kg - pw.last().weight_kg).coerceAtLeast(0.0) / d
                    }
                    pw.isNotEmpty() -> {
                        val ageDays = ((pw.first().date - pig.birth_date) / 86_400_000.0).coerceAtLeast(1.0)
                        (pw.first().weight_kg - 1.5).coerceAtLeast(0.0) / ageDays
                    }
                    else -> null
                }
            }
            val adg = if (activeAdgValues.isNotEmpty()) activeAdgValues.average() else 0.0
            val totalWeightGainKg = if (pigs.isNotEmpty()) {
                val weightGainFromLogs = pigs.sumOf { pig ->
                    val pw = allWeights.filter { it.pig_id == pig.id && it.date in startMs..endMs }.sortedBy { it.date }
                    when {
                        pw.size >= 2 -> (pw.last().weight_kg - pw.first().weight_kg).coerceAtLeast(0.0)
                        pw.size == 1 && pig.birth_date in startMs..endMs -> (pw.first().weight_kg - 1.5).coerceAtLeast(0.0)
                        else -> 0.0
                    }
                }
                when {
                    weightGainFromLogs > 0.0 -> weightGainFromLogs
                    adg > 0.0 -> pigs.size * adg * spanDays
                    else -> 0.0
                }
            } else 0.0
            val fcr = if (totalWeightGainKg > 0.0 && totalFeedKg > 0.0) totalFeedKg / totalWeightGainKg else 0.0

            val feedGrowthSummary = FeedGrowthReportSummary(
                totalFeedConsumedKg = totalFeedKg,
                totalWeightGainedKg = totalWeightGainKg,
                feedConversionRatio = fcr,
                avgDailyGainKg = adg,
                feedCostTotal = pnl.feedCost
            )

            // Breeding summary
            val serviced = periodHealthEvents.count { it.type.contains("Serviced", true) || it.type.contains("Mating", true) || it.type.contains("Insemination", true) }
            val heatChecks = periodHealthEvents.count { it.type.contains("Heat", true) }

            val breedingSummary = BreedingReportSummary(
                servicedCount = serviced,
                heatChecksCount = heatChecks,
                activePregnanciesCount = pregnancies.size,
                expectedFarrowingsInPeriodCount = pregnancies.count { it.expected_farrowing_date in startMs..endMs }
            )

            _comprehensiveReport.value = ComprehensiveReport(
                periodLabel = periodLabel,
                startDateMs = startMs,
                endDateMs = endMs,
                pnl = pnl,
                herd = herdSummary,
                health = healthSummary,
                feedGrowth = feedGrowthSummary,
                breeding = breedingSummary
            )
        }
    }

    // Backup & Restore
    private val _backupStatus = MutableStateFlow<BackupResult?>(null)
    val backupStatus: StateFlow<BackupResult?> = _backupStatus.asStateFlow()

    fun exportBackup(context: Context, uri: Uri) {
        viewModelScope.launch {
            val result = repository.exportBackup(context, uri, settingsRepository)
            _backupStatus.value = result
        }
    }

    fun importBackup(context: Context, uri: Uri) {
        viewModelScope.launch {
            val result = repository.importBackup(context, uri, settingsRepository)
            if (result is BackupResult.Success) {
                _selectedPig.value = null
                _selectedPigWeights.value = emptyList()
                _selectedPigHealth.value = emptyList()
                _selectedPigStageHistory.value = emptyList()
                _isWithdrawalActive.value = false
                loadTodayFeedingStatus()
                loadPnL()
                loadFarrowingRecords()
            }
            _backupStatus.value = result
        }
    }

    fun clearBackupStatus() {
        _backupStatus.value = null
    }

    // Auto-backup silently on app open (rolling 7 copies to Downloads/PHMS_Backups/)
    fun performAutoBackup(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            com.phms.app.data.backup.BackupManager.performAutoBackup(
                context = context,
                db = repository.db,
                settingsRepository = settingsRepository
            )
            // Silent — no UI update on success
        }
    }

    // Share backup file via Android share sheet → user picks Google Drive, WhatsApp, etc.
    fun shareBackupFile(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = com.phms.app.data.backup.BackupManager.shareBackupFile(
                context = context,
                db = repository.db,
                settingsRepository = settingsRepository
            )
            _backupStatus.value = result
        }
    }

    // Email backup — opens email client with backup file attached
    fun emailBackup(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = com.phms.app.data.backup.BackupManager.emailBackup(
                context = context,
                db = repository.db,
                settingsRepository = settingsRepository
            )
            _backupStatus.value = result
        }
    }

    private suspend fun savePreDemoSafetySnapshotIfNeeded() {
        val ctx = appContext ?: return
        val hasAnyData = repository.pigDao.getAllPigsSync().isNotEmpty() ||
            repository.feedDao.getAllIngredientsSync().isNotEmpty() ||
            repository.mixedBatchDao.getAllMixedBatchesSync().isNotEmpty() ||
            repository.expenseDao.getAllExpensesSync().isNotEmpty()
        if (hasAnyData) {
            com.phms.app.data.backup.BackupManager.performPreDemoBackup(
                context = ctx,
                db = repository.db,
                settingsRepository = settingsRepository
            )
        }
    }

    // Demo Data & Farm Data Reset
    fun loadDemoFarm(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                savePreDemoSafetySnapshotIfNeeded()
                repository.seedDemoData()
            }
            _selectedPig.value = null
            _selectedPigWeights.value = emptyList()
            _selectedPigHealth.value = emptyList()
            _selectedPigStageHistory.value = emptyList()
            _isWithdrawalActive.value = false
            loadTodayFeedingStatus()
            loadPnL()
            loadFarrowingRecords()
            onComplete()
        }
    }

    fun resetFarmData(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.resetFarmData()
            }
            _selectedPig.value = null
            _selectedPigWeights.value = emptyList()
            _selectedPigHealth.value = emptyList()
            _selectedPigStageHistory.value = emptyList()
            _isWithdrawalActive.value = false
            loadTodayFeedingStatus()
            loadPnL()
            loadFarrowingRecords()
            onComplete()
        }
    }
}

data class HerdReportSummary(
    val totalActivePigs: Int = 0,
    val pigletsCount: Int = 0,
    val weanersCount: Int = 0,
    val growersCount: Int = 0,
    val finishersCount: Int = 0,
    val sowsCount: Int = 0,
    val giltsCount: Int = 0,
    val boarsCount: Int = 0,
    val totalBornAliveInPeriod: Int = 0,
    val totalStillbornInPeriod: Int = 0,
    val totalWeanedInPeriod: Int = 0
)

data class HealthReportSummary(
    val totalEventsCount: Int = 0,
    val totalDeathsCount: Int = 0,
    val mortalityRatePct: Double = 0.0,
    val totalHealthCost: Double = 0.0,
    val activeWithdrawalCount: Int = 0,
    val diseaseBreakdown: Map<String, Int> = emptyMap()
)

data class FeedGrowthReportSummary(
    val totalFeedConsumedKg: Double = 0.0,
    val totalWeightGainedKg: Double = 0.0,
    val feedConversionRatio: Double = 0.0,
    val avgDailyGainKg: Double = 0.0,
    val feedCostTotal: Double = 0.0
)

data class BreedingReportSummary(
    val servicedCount: Int = 0,
    val heatChecksCount: Int = 0,
    val activePregnanciesCount: Int = 0,
    val expectedFarrowingsInPeriodCount: Int = 0
)

data class ComprehensiveReport(
    val periodLabel: String = "All Time",
    val startDateMs: Long = 0L,
    val endDateMs: Long = System.currentTimeMillis(),
    val pnl: PnLSummary = PnLSummary(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0.0),
    val herd: HerdReportSummary = HerdReportSummary(),
    val health: HealthReportSummary = HealthReportSummary(),
    val feedGrowth: FeedGrowthReportSummary = FeedGrowthReportSummary(),
    val breeding: BreedingReportSummary = BreedingReportSummary()
)

