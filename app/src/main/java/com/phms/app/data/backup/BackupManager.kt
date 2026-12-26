package com.phms.app.data.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.room.withTransaction
import com.google.gson.GsonBuilder
import com.phms.app.data.local.database.AppDatabase
import com.phms.app.data.local.entity.*
import com.phms.app.data.repository.FarmSettings
import com.phms.app.data.repository.SettingsRepository
import com.phms.app.domain.calculator.FeedCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.*

// ─────────────────────────────────────────────────────────────────────────────
// PHMS BACKUP / RESTORE  (v2 schema — backward-compatible with v1)
// ─────────────────────────────────────────────────────────────────────────────

const val CURRENT_BACKUP_VERSION = 2

data class PHMSBackup(
    val version: Int = CURRENT_BACKUP_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val exportedAtReadable: String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        .format(Date()),
    val pigs: List<PigEntity> = emptyList(),
    val pens: List<PenEntity> = emptyList(),
    val batches: List<BatchEntity> = emptyList(),
    val weightRecords: List<WeightRecordEntity> = emptyList(),
    val feedIngredients: List<FeedIngredientEntity> = emptyList(),
    val feedingLogs: List<FeedingLogEntity> = emptyList(),
    val feedPurchases: List<FeedPurchaseEntity> = emptyList(),
    val healthEvents: List<HealthEventEntity> = emptyList(),
    val breedingEvents: List<BreedingEventEntity> = emptyList(),
    val pregnancies: List<PregnancyEntity> = emptyList(),
    val farrowingRecords: List<FarrowingRecordEntity> = emptyList(),
    val weaningRecords: List<WeaningRecordEntity> = emptyList(),
    val giltHeatRecords: List<GiltHeatRecordEntity> = emptyList(),
    val alerts: List<AlertEntity> = emptyList(),
    val buyers: List<BuyerEntity> = emptyList(),
    val sales: List<SaleEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    // v2 additions — every Room entity & FarmSettings preserved losslessly
    val growthStages: List<GrowthStageEntity> = emptyList(),
    val pigStageHistory: List<PigStageHistoryEntity> = emptyList(),
    val penOccupancyHistory: List<PenOccupancyHistoryEntity> = emptyList(),
    val growthTargets: List<GrowthTargetEntity> = emptyList(),
    val feedFormulas: List<FeedFormulaEntity> = emptyList(),
    val mixedBatches: List<MixedBatchEntity> = emptyList(),
    val symptoms: List<SymptomEntity> = emptyList(),
    val quarantines: List<QuarantineEntity> = emptyList(),
    val farmSettings: FarmSettings? = null,
    val pigPhotosBase64: Map<String, String> = emptyMap()
)

sealed class BackupResult {
    data class Success(val message: String) : BackupResult()
    data class Error(val message: String) : BackupResult()
}

object BackupManager {

    private val gson = GsonBuilder().setPrettyPrinting().create()
    private const val MAX_PHOTO_BYTES = 1024 * 1024 // 1 MB per local pig photo
    private const val MAX_TOTAL_PHOTO_BYTES = 12 * 1024 * 1024 // 12 MB total embedded photos

    /** Serialize a [PHMSBackup] to JSON (used both by Android exports and unit tests). */
    fun toJson(backup: PHMSBackup): String = gson.toJson(backup)

    /**
     * Parse and normalize JSON into [PHMSBackup]. Legacy v1 JSON lacks v2 keys so Gson
     * leaves omitted Kotlin list/map properties null at runtime; [normalizeBackup]
     * converts every nullable runtime slot to safe empty collections.
     */
    fun parseBackupJson(json: String): PHMSBackup? {
        val raw = gson.fromJson(json, PHMSBackup::class.java) ?: return null
        return normalizeBackup(raw)
    }

    @Suppress("USELESS_ELVIS")
    fun normalizeBackup(raw: PHMSBackup): PHMSBackup {
        return raw.copy(
            exportedAtReadable = raw.exportedAtReadable ?: "",
            pigs = raw.pigs ?: emptyList(),
            pens = raw.pens ?: emptyList(),
            batches = raw.batches ?: emptyList(),
            weightRecords = raw.weightRecords ?: emptyList(),
            feedIngredients = raw.feedIngredients ?: emptyList(),
            feedingLogs = raw.feedingLogs ?: emptyList(),
            feedPurchases = raw.feedPurchases ?: emptyList(),
            healthEvents = raw.healthEvents ?: emptyList(),
            breedingEvents = raw.breedingEvents ?: emptyList(),
            pregnancies = raw.pregnancies ?: emptyList(),
            farrowingRecords = raw.farrowingRecords ?: emptyList(),
            weaningRecords = raw.weaningRecords ?: emptyList(),
            giltHeatRecords = raw.giltHeatRecords ?: emptyList(),
            alerts = raw.alerts ?: emptyList(),
            buyers = raw.buyers ?: emptyList(),
            sales = raw.sales ?: emptyList(),
            expenses = raw.expenses ?: emptyList(),
            growthStages = raw.growthStages ?: emptyList(),
            pigStageHistory = raw.pigStageHistory ?: emptyList(),
            penOccupancyHistory = raw.penOccupancyHistory ?: emptyList(),
            growthTargets = raw.growthTargets ?: emptyList(),
            feedFormulas = raw.feedFormulas ?: emptyList(),
            mixedBatches = raw.mixedBatches ?: emptyList(),
            symptoms = raw.symptoms ?: emptyList(),
            quarantines = raw.quarantines ?: emptyList(),
            pigPhotosBase64 = raw.pigPhotosBase64 ?: emptyMap()
        )
    }

    // ─── EXPORT ──────────────────────────────────────────────────────────────

    suspend fun exportToUri(
        context: Context,
        db: AppDatabase,
        uri: Uri,
        settingsRepository: SettingsRepository? = null
    ): BackupResult = withContext(Dispatchers.IO) {
        try {
            val backup = collectAllData(
                db = db,
                settingsRepository = settingsRepository,
                photoContext = context,
                includePhotos = true
            )
            val json = toJson(backup)

            context.contentResolver.openOutputStream(uri)?.use { out ->
                OutputStreamWriter(out, Charsets.UTF_8).use { writer ->
                    writer.write(json)
                }
            } ?: return@withContext BackupResult.Error("Could not open output stream for file")

            BackupResult.Success(
                "Backup saved!\n" +
                    "${backup.pigs.size} pigs · ${backup.healthEvents.size} health events · " +
                    "${backup.feedingLogs.size} feed logs · ${backup.mixedBatches.size} mixed batches\n" +
                    "Exported: ${backup.exportedAtReadable}"
            )
        } catch (e: Exception) {
            BackupResult.Error("Export failed: ${e.message}")
        }
    }

    // ─── AUTO-BACKUP & PRE-DEMO SNAPSHOTS ─────────────────────────────────────

    suspend fun performAutoBackup(
        context: Context,
        db: AppDatabase,
        settingsRepository: SettingsRepository? = null
    ): BackupResult = writeLocalSnapshot(
        context = context,
        db = db,
        settingsRepository = settingsRepository,
        prefix = "PHMS_auto_",
        datePattern = "yyyy-MM-dd_HH-mm",
        includePhotos = false,
        publishToPublicDownloads = false,
        maxKeep = 7
    )

    /**
     * Captures a full pre-demo safety snapshot (including FarmSettings and local pig photos)
     * before loading Demo Herd, and publishes it to Downloads/PHMS_Backups/ so it is visible
     * in Settings -> Restore Backup.
     */
    suspend fun performPreDemoBackup(
        context: Context,
        db: AppDatabase,
        settingsRepository: SettingsRepository? = null
    ): BackupResult = writeLocalSnapshot(
        context = context,
        db = db,
        settingsRepository = settingsRepository,
        prefix = "PHMS_pre_demo_",
        datePattern = "yyyy-MM-dd_HH-mm-ss",
        includePhotos = true,
        publishToPublicDownloads = true,
        maxKeep = 5
    )

    private suspend fun writeLocalSnapshot(
        context: Context,
        db: AppDatabase,
        settingsRepository: SettingsRepository?,
        prefix: String,
        datePattern: String,
        includePhotos: Boolean,
        publishToPublicDownloads: Boolean,
        maxKeep: Int
    ): BackupResult = withContext(Dispatchers.IO) {
        try {
            val backup = collectAllData(
                db = db,
                settingsRepository = settingsRepository,
                photoContext = if (includePhotos) context else null,
                includePhotos = includePhotos
            )
            val json = toJson(backup)
            val dateFmt = SimpleDateFormat(datePattern, Locale.getDefault())
            val fileName = "${prefix}${dateFmt.format(Date())}.json"

            // 1. Guaranteed app-internal snapshot (immune to scoped-storage restrictions)
            val internalDir = File(context.filesDir, "PHMS_Backups").apply { mkdirs() }
            File(internalDir, fileName).writeText(json, Charsets.UTF_8)
            pruneSnapshotFiles(internalDir, prefix, maxKeep)

            // 2. Also write into user-visible Downloads/PHMS_Backups/ when requested
            if (publishToPublicDownloads) {
                writeToPublicDownloads(context, fileName, json, prefix, maxKeep)
            }

            BackupResult.Success(
                "Backup snapshot saved ($fileName): ${backup.pigs.size} pigs, " +
                    "${backup.mixedBatches.size} mixed batches, ${backup.healthEvents.size} health events"
            )
        } catch (e: Exception) {
            BackupResult.Error("Snapshot backup failed: ${e.message}")
        }
    }

    private fun pruneSnapshotFiles(dir: File, prefix: String, maxKeep: Int) {
        val matches = dir.listFiles { f ->
            f.name.startsWith(prefix) && f.name.endsWith(".json")
        }?.sortedByDescending { it.lastModified() } ?: emptyList()
        matches.drop(maxKeep).forEach { it.delete() }
    }

    private fun writeToPublicDownloads(
        context: Context,
        fileName: String,
        json: String,
        prefix: String,
        maxKeep: Int
    ) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/json")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/PHMS_Backups")
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (itemUri != null) {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        OutputStreamWriter(out, Charsets.UTF_8).use { it.write(json) }
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val publicDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "PHMS_Backups"
                ).apply { mkdirs() }
                File(publicDir, fileName).writeText(json, Charsets.UTF_8)
                pruneSnapshotFiles(publicDir, prefix, maxKeep)
            }
        } catch (_: Exception) {
            // App-internal snapshot already succeeded; public mirror is best-effort
        }
    }

    // ─── SHARE BACKUP (Google Drive / WhatsApp via share sheet) ──────────────

    suspend fun shareBackupFile(
        context: Context,
        db: AppDatabase,
        settingsRepository: SettingsRepository? = null
    ): BackupResult = withContext(Dispatchers.IO) {
        try {
            val backup = collectAllData(
                db = db,
                settingsRepository = settingsRepository,
                photoContext = context,
                includePhotos = true
            )
            val json = toJson(backup)
            val dateFmt = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault())
            val fileName = "PHMS_backup_${dateFmt.format(Date())}.json"

            val cacheDir = File(context.cacheDir, "backups")
            cacheDir.mkdirs()
            val file = File(cacheDir, fileName)
            file.writeText(json, Charsets.UTF_8)

            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(android.content.Intent.EXTRA_SUBJECT, "PHMS Farm Backup - ${backup.exportedAtReadable}")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = android.content.Intent.createChooser(shareIntent, "Save backup to...")
            chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)

            BackupResult.Success("Backup ready to share! Choose Google Drive or WhatsApp to save.")
        } catch (e: Exception) {
            BackupResult.Error("Share backup failed: ${e.message}")
        }
    }

    // ─── EMAIL BACKUP ─────────────────────────────────────────────────────────

    suspend fun emailBackup(
        context: Context,
        db: AppDatabase,
        settingsRepository: SettingsRepository? = null
    ): BackupResult = withContext(Dispatchers.IO) {
        try {
            val backup = collectAllData(
                db = db,
                settingsRepository = settingsRepository,
                photoContext = context,
                includePhotos = true
            )
            val json = toJson(backup)
            val dateFmt = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault())
            val fileName = "PHMS_backup_${dateFmt.format(Date())}.json"

            val cacheDir = File(context.cacheDir, "backups")
            cacheDir.mkdirs()
            val file = File(cacheDir, fileName)
            file.writeText(json, Charsets.UTF_8)

            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val emailIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "message/rfc822"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(android.content.Intent.EXTRA_SUBJECT, "PHMS Farm Backup - ${backup.exportedAtReadable}")
                putExtra(
                    android.content.Intent.EXTRA_TEXT,
                    "Attached is your PHMS farm data backup.\n\n" +
                        "Farm data: ${backup.pigs.size} pigs, ${backup.mixedBatches.size} mixed batches, " +
                        "${backup.healthEvents.size} health events, ${backup.sales.size} sales records\n" +
                        "Exported: ${backup.exportedAtReadable}\n\n" +
                        "To restore: open PHMS app -> Settings -> Restore Backup -> select this file."
                )
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = android.content.Intent.createChooser(emailIntent, "Email backup via...")
            chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)

            BackupResult.Success("Opening email app with backup attached...")
        } catch (e: Exception) {
            BackupResult.Error("Email backup failed: ${e.message}")
        }
    }

    private suspend fun collectAllData(
        db: AppDatabase,
        settingsRepository: SettingsRepository? = null,
        photoContext: Context? = null,
        includePhotos: Boolean = false
    ): PHMSBackup {
        val pigDao = db.pigDao()
        val penDao = db.penDao()
        val batchDao = db.batchDao()
        val growthStageDao = db.growthStageDao()
        val feedDao = db.feedDao()
        val mixedBatchDao = db.mixedBatchDao()
        val healthDao = db.healthDao()
        val breedingDao = db.breedingDao()
        val marketDao = db.marketDao()
        val expenseDao = db.expenseDao()

        val pigs = pigDao.getAllPigsSync()
        val encodedPhotos = if (includePhotos && photoContext != null) {
            encodePigPhotos(photoContext, pigs)
        } else {
            emptyMap()
        }

        return PHMSBackup(
            version = CURRENT_BACKUP_VERSION,
            pigs = pigs,
            pens = penDao.getAllPensSync(),
            batches = batchDao.getAllBatchesSync(),
            weightRecords = pigDao.getAllWeightRecordsSync(),
            feedIngredients = feedDao.getAllIngredientsSync(),
            feedingLogs = feedDao.getAllFeedingLogsSync(),
            feedPurchases = feedDao.getAllFeedPurchasesSync(),
            healthEvents = healthDao.getAllHealthEventsSync(),
            breedingEvents = breedingDao.getAllBreedingEventsSync(),
            pregnancies = breedingDao.getAllPregnanciesSync(),
            farrowingRecords = breedingDao.getAllFarrowingRecordsSync(),
            weaningRecords = breedingDao.getAllWeaningRecordsSync(),
            giltHeatRecords = breedingDao.getAllGiltHeatRecordsSync(),
            alerts = db.alertDao().getAllAlertsSync(),
            buyers = marketDao.getAllBuyersSync(),
            sales = marketDao.getAllSalesSync(),
            expenses = expenseDao.getAllExpensesSync(),
            growthStages = growthStageDao.getAllStagesSync(),
            pigStageHistory = growthStageDao.getAllStageHistorySync(),
            penOccupancyHistory = growthStageDao.getAllOccupancyHistorySync(),
            growthTargets = growthStageDao.getAllGrowthTargetsSync(),
            feedFormulas = feedDao.getAllFormulasSync(),
            mixedBatches = mixedBatchDao.getAllMixedBatchesSync(),
            symptoms = healthDao.getAllSymptomsSync(),
            quarantines = healthDao.getAllQuarantinesSync(),
            farmSettings = settingsRepository?.get(),
            pigPhotosBase64 = encodedPhotos
        )
    }

    private fun encodePigPhotos(context: Context, pigs: List<PigEntity>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        var totalBytes = 0
        for (pig in pigs) {
            val rawPath = pig.photo_path?.takeIf { it.isNotBlank() } ?: continue
            if (result.containsKey(rawPath)) continue
            val bytes = readUriOrFileBytes(context, rawPath) ?: continue
            if (bytes.isEmpty() || bytes.size > MAX_PHOTO_BYTES) continue
            if (totalBytes + bytes.size > MAX_TOTAL_PHOTO_BYTES) break
            result[rawPath] = Base64.encodeToString(bytes, Base64.NO_WRAP)
            totalBytes += bytes.size
        }
        return result
    }

    private fun readUriOrFileBytes(context: Context, pathOrUri: String): ByteArray? {
        return try {
            when {
                pathOrUri.startsWith("file://") -> {
                    val file = Uri.parse(pathOrUri).path?.let { File(it) }
                    if (file != null && file.exists() && file.length() <= MAX_PHOTO_BYTES) file.readBytes() else null
                }
                pathOrUri.startsWith("content://") -> {
                    context.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use { stream ->
                        val chunk = stream.readBytes()
                        if (chunk.size <= MAX_PHOTO_BYTES) chunk else null
                    }
                }
                else -> {
                    val file = File(pathOrUri)
                    if (file.exists() && file.length() <= MAX_PHOTO_BYTES) file.readBytes() else null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun restoreMissingPigPhotos(
        context: Context,
        pigs: List<PigEntity>,
        encodedPhotos: Map<String, String>
    ): List<PigEntity> {
        if (encodedPhotos.isEmpty()) return pigs
        val photoDir = File(context.filesDir, "pig_photos").apply { mkdirs() }
        val restoredPaths = mutableMapOf<String, String>()

        return pigs.map { pig ->
            val rawPath = pig.photo_path?.takeIf { it.isNotBlank() } ?: return@map pig
            val mapped = restoredPaths[rawPath]
            if (mapped != null) {
                return@map pig.copy(photo_path = mapped)
            }

            // If original local file still exists on disk, keep original path untouched
            val existingLocal = when {
                rawPath.startsWith("file://") -> Uri.parse(rawPath).path?.let { File(it).exists() } == true
                rawPath.startsWith("/") -> File(rawPath).exists()
                else -> false
            }
            if (existingLocal) {
                return@map pig
            }

            val b64 = encodedPhotos[rawPath] ?: return@map pig
            try {
                val decoded = Base64.decode(b64, Base64.DEFAULT)
                val outFile = File(photoDir, "restored_${pig.id}_${System.currentTimeMillis()}.jpg")
                outFile.writeBytes(decoded)
                val newUri = Uri.fromFile(outFile).toString()
                restoredPaths[rawPath] = newUri
                pig.copy(photo_path = newUri)
            } catch (_: Exception) {
                pig
            }
        }
    }

    // ─── IMPORT ──────────────────────────────────────────────────────────────

    suspend fun importFromUri(
        context: Context,
        db: AppDatabase,
        uri: Uri,
        settingsRepository: SettingsRepository? = null
    ): BackupResult = withContext(Dispatchers.IO) {
        try {
            val json = context.contentResolver.openInputStream(uri)?.use { input ->
                InputStreamReader(input, Charsets.UTF_8).readText()
            } ?: return@withContext BackupResult.Error("Could not read backup file")

            val parsed = parseBackupJson(json)
                ?: return@withContext BackupResult.Error("Backup file is empty or corrupted")

            if (parsed.version !in 1..CURRENT_BACKUP_VERSION) {
                return@withContext BackupResult.Error(
                    "Unsupported backup version (${parsed.version}). Please update the app."
                )
            }

            val pigsWithPhotos = restoreMissingPigPhotos(context, parsed.pigs, parsed.pigPhotosBase64)
            val safeBackup = parsed.copy(pigs = pigsWithPhotos)

            restoreAllData(db, safeBackup)

            safeBackup.farmSettings?.let { restoredSettings ->
                settingsRepository?.save(restoredSettings.copy(isOnboarded = true))
            }

            BackupResult.Success(
                "Restore complete!\n" +
                    "${safeBackup.pigs.size} pigs · ${safeBackup.mixedBatches.size} mixed batches · ${safeBackup.healthEvents.size} health events\n" +
                    "Backup was from: ${safeBackup.exportedAtReadable}"
            )
        } catch (e: Exception) {
            BackupResult.Error("Import failed: ${e.message}")
        }
    }

    suspend fun restoreAllData(db: AppDatabase, rawBackup: PHMSBackup) {
        val backup = normalizeBackup(rawBackup)
        val pigDao = db.pigDao()
        val penDao = db.penDao()
        val batchDao = db.batchDao()
        val growthStageDao = db.growthStageDao()
        val feedDao = db.feedDao()
        val mixedBatchDao = db.mixedBatchDao()
        val healthDao = db.healthDao()
        val breedingDao = db.breedingDao()
        val marketDao = db.marketDao()
        val expenseDao = db.expenseDao()
        val alertDao = db.alertDao()

        db.withTransaction {
            // 1. Delete existing data cleanly across every table
            pigDao.deleteAllWeightRecords()
            feedDao.deleteAllFeedingLogs()
            feedDao.deleteAllFeedPurchases()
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
            expenseDao.deleteAllExpenses()
            alertDao.deleteAllAlerts()
            growthStageDao.deleteAllStageHistory()
            growthStageDao.deleteAllOccupancyHistory()
            growthStageDao.deleteAllGrowthTargets()
            pigDao.deleteAllPigs()
            batchDao.deleteAllBatches()
            penDao.deleteAllPens()
            feedDao.deleteAllIngredients()
            marketDao.deleteAllBuyers()

            // 2. Restore lookup / reference tables first
            if (backup.growthStages.isNotEmpty()) {
                growthStageDao.deleteAllStages()
                growthStageDao.insertStages(backup.growthStages)
            } else if (growthStageDao.getAllStagesSync().isEmpty()) {
                growthStageDao.insertStages(FeedCalculator.DEFAULT_STAGES)
            }
            if (backup.growthTargets.isNotEmpty()) growthStageDao.insertGrowthTargets(backup.growthTargets)
            if (backup.pens.isNotEmpty()) penDao.insertAllPens(backup.pens)
            if (backup.batches.isNotEmpty()) batchDao.insertAllBatches(backup.batches)

            // 3. Pigs & stage/pen history
            if (backup.pigs.isNotEmpty()) pigDao.insertAllPigs(backup.pigs)
            if (backup.pigStageHistory.isNotEmpty()) growthStageDao.insertAllStageHistory(backup.pigStageHistory)
            if (backup.penOccupancyHistory.isNotEmpty()) growthStageDao.insertAllOccupancyHistory(backup.penOccupancyHistory)
            if (backup.weightRecords.isNotEmpty()) pigDao.insertAllWeightRecords(backup.weightRecords)

            // 4. Feed inventory, mixed batches, formulas & logs
            if (backup.feedIngredients.isNotEmpty()) feedDao.insertAllIngredients(backup.feedIngredients)
            if (backup.mixedBatches.isNotEmpty()) mixedBatchDao.insertAllMixedBatches(backup.mixedBatches)
            if (backup.feedFormulas.isNotEmpty()) feedDao.insertAllFormulas(backup.feedFormulas)
            if (backup.feedingLogs.isNotEmpty()) feedDao.insertAllFeedingLogs(backup.feedingLogs)
            if (backup.feedPurchases.isNotEmpty()) feedDao.insertAllFeedPurchases(backup.feedPurchases)

            // 5. Health, symptoms & quarantines
            if (backup.healthEvents.isNotEmpty()) healthDao.insertAllHealthEvents(backup.healthEvents)
            if (backup.symptoms.isNotEmpty()) healthDao.insertAllSymptoms(backup.symptoms)
            if (backup.quarantines.isNotEmpty()) healthDao.insertAllQuarantines(backup.quarantines)

            // 6. Breeding
            if (backup.breedingEvents.isNotEmpty()) breedingDao.insertAllBreedingEvents(backup.breedingEvents)
            if (backup.pregnancies.isNotEmpty()) breedingDao.insertAllPregnancies(backup.pregnancies)
            if (backup.farrowingRecords.isNotEmpty()) breedingDao.insertAllFarrowingRecords(backup.farrowingRecords)
            if (backup.weaningRecords.isNotEmpty()) breedingDao.insertAllWeaningRecords(backup.weaningRecords)
            if (backup.giltHeatRecords.isNotEmpty()) breedingDao.insertAllGiltHeatRecords(backup.giltHeatRecords)

            // 7. Market & Finance
            if (backup.buyers.isNotEmpty()) marketDao.insertAllBuyers(backup.buyers)
            if (backup.sales.isNotEmpty()) marketDao.insertAllSales(backup.sales)
            if (backup.expenses.isNotEmpty()) expenseDao.insertAllExpenses(backup.expenses)

            // 8. Alerts
            if (backup.alerts.isNotEmpty()) alertDao.insertAllAlerts(backup.alerts)
        }
    }
}
