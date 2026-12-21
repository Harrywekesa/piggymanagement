package com.phms.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.phms.app.data.local.database.AppDatabase
import com.phms.app.data.local.entity.AlertEntity
import com.phms.app.data.repository.SettingsRepository
import com.phms.app.domain.engine.AutoFeedingEngine
import com.phms.app.domain.engine.OutbreakDetector
import com.phms.app.domain.engine.PromotionEngine
import com.phms.app.domain.engine.VaccinationEngine
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class DailyAlertWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val db = AppDatabase.getInstance(applicationContext)
        val settings = SettingsRepository(applicationContext).get()
        val now = System.currentTimeMillis()
        val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

        // 1. Run Promotion Engine checks (honors alertPromotion preference)
        if (settings.alertPromotion) {
            val promotionEngine = PromotionEngine(db.pigDao(), db.growthStageDao(), db.alertDao())
            promotionEngine.checkAndGeneratePromotionAlerts(now)
        }

        // 2. Low Feed Stock Check (honors alertLowFeed preference + deduplication)
        if (settings.alertLowFeed) {
            val mixedBatchesWithStock = db.mixedBatchDao().getAllMixedBatchesSync().filter { it.remaining_kg > 0.01 }
            if (mixedBatchesWithStock.isNotEmpty()) {
                val totalReadyKg = mixedBatchesWithStock.sumOf { it.remaining_kg }
                if (totalReadyKg <= 15.0) {
                    val alertType = "Low Feed"
                    val msg = "Mixed batch feed is running LOW (${String.format(Locale.US, "%.1f", totalReadyKg)} kg remaining across ${mixedBatchesWithStock.size} batch(es))."
                    val existing = db.alertDao().getActiveAlertByKeyword(alertType, "Mixed batch feed")
                    if (existing == null) {
                        db.alertDao().insertAlert(
                            AlertEntity(
                                type = alertType,
                                priority = "High",
                                message = msg,
                                created_date = now
                            )
                        )
                    }
                }
            } else {
                val ingredients = db.feedDao().getAllIngredientsSync()
                    .filter { !AutoFeedingEngine.isMicroAdditiveIngredient(it) }
                for (ing in ingredients) {
                    if (ing.stock_kg <= ing.reorder_level) {
                        val alertType = "Low Feed"
                        val msg = "${ing.name} stock is LOW (${ing.stock_kg} kg remaining, reorder level: ${ing.reorder_level} kg)."
                        val existing = db.alertDao().getActiveAlertByKeyword(alertType, ing.name)
                        if (existing == null) {
                            db.alertDao().insertAlert(
                                AlertEntity(
                                    type = alertType,
                                    priority = "High",
                                    message = msg,
                                    created_date = now
                                )
                            )
                        }
                    }
                }
            }
        }

        // 3. Outbreak Detection (critical biosecurity check + deduplication)
        val outbreakPenIds = OutbreakDetector.detectOutbreaks(db.healthDao(), now)
        for (penId in outbreakPenIds) {
            val pen = db.penDao().getPenById(penId)
            val penName = pen?.name ?: "Pen #$penId"
            val msg = "DISEASE OUTBREAK DETECTED: 2 or more pigs in $penName show symptoms within 48 hours!"
            val existing = db.alertDao().getActiveAlertByKeyword("Mortality Spike", penName)
            if (existing == null) {
                db.alertDao().insertAlert(
                    AlertEntity(
                        type = "Mortality Spike",
                        priority = "Critical",
                        message = msg,
                        created_date = now
                    )
                )
            }
        }

        // 4. Drug Withdrawal Check (honors alertWithdrawal preference + deduplication)
        if (settings.alertWithdrawal) {
            val withdrawalEvents = db.healthDao().getEventsWithWithdrawal()
            val activePigs = db.pigDao().getActivePigsSync()
            for (event in withdrawalEvents) {
                val withdrawalEndMs = event.date + TimeUnit.DAYS.toMillis(event.withdrawal_days.toLong())
                if (now < withdrawalEndMs) {
                    val pig = activePigs.find { it.id == event.pig_id }
                    val targetName = if (pig != null) "Pig #${pig.tag_number}" else if (event.target_category != null) "Category ${event.target_category}" else "Herd"
                    val endDateStr = dateFormat.format(Date(withdrawalEndMs))
                    val msg = "WITHDRAWAL ACTIVE: $targetName is under ${event.product} withdrawal until $endDateStr. DO NOT SELL OR SLAUGHTER!"

                    val existing = if (event.pig_id != null) {
                        db.alertDao().getActiveAlertForPig("Withdrawal Active", event.pig_id)
                    } else {
                        db.alertDao().getActiveAlertByTypeAndMessage("Withdrawal Active", msg)
                    }
                    if (existing == null) {
                        db.alertDao().insertAlert(
                            AlertEntity(
                                type = "Withdrawal Active",
                                priority = "Critical",
                                related_pig_id = event.pig_id,
                                message = msg,
                                created_date = now
                            )
                        )
                    }
                }
            }
        }

        // 5. Farrowing Alerts (calendar-day accurate, honors alertFarrowing preference + deduplication)
        if (settings.alertFarrowing) {
            val activePregnancies = db.breedingDao().getActivePregnanciesSync()
            val activePigs = db.pigDao().getActivePigsSync()
            val todayMidnight = AutoFeedingEngine.dayStartMs(now)
            for (preg in activePregnancies) {
                val expectedMidnight = AutoFeedingEngine.dayStartMs(preg.expected_farrowing_date)
                val daysRemaining = ((expectedMidnight - todayMidnight) / TimeUnit.DAYS.toMillis(1)).coerceAtLeast(0L)
                if (daysRemaining <= 5) {
                    val sow = activePigs.find { it.id == preg.sow_id }
                    val sowTag = sow?.tag_number ?: "${preg.sow_id}"
                    val dueDateStr = dateFormat.format(Date(preg.expected_farrowing_date))
                    val msg = if (daysRemaining == 0L) {
                        "FARROWING DUE TODAY: Sow #$sowTag is expected to farrow today! Prepare farrowing pen and heating lamps."
                    } else {
                        "UPCOMING FARROWING: Sow #$sowTag is due in $daysRemaining day${if (daysRemaining == 1L) "" else "s"} (Expected: $dueDateStr)."
                    }
                    val existing = db.alertDao().getActiveAlertForPig("Farrowing", preg.sow_id)
                    if (existing == null) {
                        db.alertDao().insertAlert(
                            AlertEntity(
                                type = "Farrowing",
                                priority = if (daysRemaining <= 2) "Critical" else "High",
                                related_pig_id = preg.sow_id,
                                message = msg,
                                created_date = now
                            )
                        )
                    }
                }
            }
        }

        // 6. Overcrowding Check (honors alertOvercrowding preference + deduplication)
        if (settings.alertOvercrowding) {
            val pens = db.penDao().getAllPensSync()
            val activePigs = db.pigDao().getActivePigsSync()
            for (pen in pens) {
                val count = activePigs.count { it.pen_id == pen.id }
                if (pen.capacity > 0 && count > pen.capacity) {
                    val msg = "OVERCROWDING: ${pen.name} holds $count pigs (Capacity: ${pen.capacity}). Move excess pigs to reduce stress and disease risk."
                    val existing = db.alertDao().getActiveAlertByKeyword("Overcrowding", pen.name)
                    if (existing == null) {
                        db.alertDao().insertAlert(
                            AlertEntity(
                                type = "Overcrowding",
                                priority = "High",
                                message = msg,
                                created_date = now
                            )
                        )
                    }
                }
            }
        }

        // 6b. Vaccination Schedule Check (honors alertVaccination preference + deduplication)
        if (settings.alertVaccination) {
            val activePigs = db.pigDao().getActivePigsSync()
            val activePregs = db.breedingDao().getActivePregnanciesSync()
            val allHealthEvents = db.healthDao().getAllEventsSync()
            val vaccReport = VaccinationEngine.evaluateHerd(activePigs, activePregs, allHealthEvents, now)
            val surfacedVaccAlerts = db.alertDao().getActiveAlertsSync(now)
                .filter { it.type.equals("Vaccination", ignoreCase = true) && it.status == "Active" }

            for (summary in vaccReport.protocols) {
                val urgentTargets = summary.overdueItems + summary.dueNowItems.filter { it.daysUntilDue <= 3 }
                if (urgentTargets.isNotEmpty()) {
                    val existing = db.alertDao().getActiveAlertByKeyword("Vaccination", summary.protocol.shortName)
                    if (existing == null) {
                        val tags = urgentTargets.take(3).joinToString(", ") { "#${it.pig.tag_number}" }
                        val more = if (urgentTargets.size > 3) " +${urgentTargets.size - 3} more" else ""
                        val statusLabel = if (summary.overdueItems.isNotEmpty()) "OVERDUE" else "DUE SOON"
                        val msg = "VACCINATION $statusLabel: ${summary.protocol.shortName} for ${urgentTargets.size} pig(s) ($tags$more)."
                        db.alertDao().insertAlert(
                            AlertEntity(
                                type = "Vaccination",
                                priority = if (summary.overdueItems.isNotEmpty()) "High" else "Medium",
                                related_pig_id = if (urgentTargets.size == 1) urgentTargets.first().pig.id else null,
                                message = msg,
                                created_date = now
                            )
                        )
                    }
                } else if (summary.actionNeededCount == 0) {
                    surfacedVaccAlerts
                        .filter { it.message.contains(summary.protocol.shortName, ignoreCase = true) }
                        .forEach { db.alertDao().markAlertDone(it.id) }
                }
            }
        }

        // 7. Auto Daily Feeding (catches up missed days + logs today; gated by autoFeedingEnabled setting)
        if (settings.autoFeedingEnabled) {
            val settingsRepo = SettingsRepository(applicationContext)
            val handledDayMs = AutoFeedingEngine.catchUpMissedAutoFeedings(
                pigDao = db.pigDao(),
                feedDao = db.feedDao(),
                growthStageDao = db.growthStageDao(),
                breedingDao = db.breedingDao(),
                alertDao = db.alertDao(),
                mixedBatchDao = db.mixedBatchDao(),
                lastAutoFeedDateMs = settings.lastAutoFeedDateMs,
                nowMs = now
            )
            if (handledDayMs > settings.lastAutoFeedDateMs) {
                settingsRepo.save(settingsRepo.get().copy(lastAutoFeedDateMs = handledDayMs))
            }
        }

        // 8. System Status Bar Popups for critical farm events (Farrowing <=2d/today, Feed depletion/<=2d left, Critical alerts)
        com.phms.app.notifications.FarmNotificationHelper.evaluateAndNotifyCriticalAlerts(
            context = applicationContext,
            db = db,
            settings = settings,
            nowMs = now
        )

        return Result.success()
    }
}
