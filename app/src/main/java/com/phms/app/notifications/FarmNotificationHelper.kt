package com.phms.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.phms.app.MainActivity
import com.phms.app.R
import com.phms.app.data.local.database.AppDatabase
import com.phms.app.data.local.entity.AlertEntity
import com.phms.app.data.repository.FarmSettings
import com.phms.app.domain.engine.AutoFeedingEngine
import com.phms.app.domain.engine.VaccinationEngine
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

object FarmNotificationHelper {
    const val CHANNEL_ID_CRITICAL = "phms_critical_alerts"
    private const val PREFS_NAME = "phms_notifications_prefs"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID_CRITICAL)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID_CRITICAL,
                    "Critical Farm Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Popup alerts for sows due to farrow, mixed feed depletion, low feed stock, and disease risks."
                    enableVibration(true)
                    enableLights(true)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun postCriticalNotification(
        context: Context,
        dedupKey: String,
        notificationId: Int,
        title: String,
        body: String,
        targetRoute: String = "alerts",
        forceNotifyToday: Boolean = false
    ) {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val todayMidnight = AutoFeedingEngine.dayStartMs(System.currentTimeMillis())
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastNotifiedDay = prefs.getLong(dedupKey, 0L)
        if (!forceNotifyToday && lastNotifiedDay == todayMidnight) {
            return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("nav_route", targetRoute)
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        val pendingIntent = PendingIntent.getActivity(context, notificationId, intent, pendingFlags)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID_CRITICAL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            prefs.edit().putLong(dedupKey, todayMidnight).apply()
        } catch (_: SecurityException) {
            // Permission revoked mid-flight
        }
    }

    suspend fun evaluateAndNotifyCriticalAlerts(
        context: Context,
        db: AppDatabase,
        settings: FarmSettings,
        nowMs: Long = System.currentTimeMillis()
    ) {
        ensureChannel(context)
        val todayMidnight = AutoFeedingEngine.dayStartMs(nowMs)
        val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        val activePigs = db.pigDao().getActivePigsSync()

        // 1. Farrowing Alerts (Popup for <= 2 days remaining or Due Today)
        if (settings.alertFarrowing) {
            val activePregnancies = db.breedingDao().getActivePregnanciesSync()
            for (preg in activePregnancies) {
                val expectedMidnight = AutoFeedingEngine.dayStartMs(preg.expected_farrowing_date)
                val calendarDaysRemaining = ((expectedMidnight - todayMidnight) / TimeUnit.DAYS.toMillis(1)).toInt()
                val sow = activePigs.find { it.id == preg.sow_id }
                val sowTag = sow?.tag_number ?: "${preg.sow_id}"
                val dueDateStr = dateFormat.format(Date(preg.expected_farrowing_date))

                if (calendarDaysRemaining <= 2) {
                    val (title, body, dedupKey) = when {
                        calendarDaysRemaining <= 0 -> Triple(
                            "Farrowing DUE TODAY - Sow #$sowTag",
                            "Sow #$sowTag is due to farrow today ($dueDateStr)! Prepare farrowing pen & heat lamps.",
                            "farrow_${preg.id}_today"
                        )
                        else -> Triple(
                            "Farrowing in $calendarDaysRemaining day${if (calendarDaysRemaining == 1) "" else "s"} - Sow #$sowTag",
                            "Expected farrowing on $dueDateStr. Prepare farrowing pen and bedding now.",
                            "farrow_${preg.id}_d$calendarDaysRemaining"
                        )
                    }
                    postCriticalNotification(
                        context = context,
                        dedupKey = dedupKey,
                        notificationId = 2000 + preg.id.toInt(),
                        title = title,
                        body = body,
                        targetRoute = "breeding"
                    )
                }
            }
        }

        // 2. Mixed Batch Feed Depletion & <= 2 Days Remaining Alerts
        if (settings.alertLowFeed && activePigs.isNotEmpty()) {
            val allBatches = db.mixedBatchDao().getAllMixedBatchesSync()
            val sevenDaysAgo = nowMs - TimeUnit.DAYS.toMillis(7)
            val recentLogs = db.feedDao().getFeedingLogsSince(sevenDaysAgo)
            val plannedPlans = AutoFeedingEngine.prepareDailyFeedingPlan(
                pigDao = db.pigDao(),
                feedDao = db.feedDao(),
                growthStageDao = db.growthStageDao(),
                breedingDao = db.breedingDao(),
                mixedBatchDao = db.mixedBatchDao(),
                now = nowMs
            )
            val plannedDailyKg = plannedPlans.sumOf { it.totalFeedKg }

            val activeBatches = allBatches.filter { it.remaining_kg > 0.01 }
            for (batch in activeBatches) {
                val batchLogs = recentLogs.filter { it.mixed_batch_id == batch.id }
                val spanDays = maxOf(
                    1.0,
                    ceil(((nowMs - minOf(batch.created_date, batchLogs.minOfOrNull { it.date } ?: batch.created_date)).coerceAtLeast(0L)) / 86400000.0)
                ).coerceAtMost(7.0)
                val historicalBurnKg = batchLogs.sumOf { it.quantity_kg } / spanDays
                val effectiveDailyRate = when {
                    historicalBurnKg > 0.05 -> historicalBurnKg
                    plannedDailyKg > 0.05 -> plannedDailyKg
                    else -> 0.0
                }
                if (effectiveDailyRate > 0.05) {
                    val daysLeft = batch.remaining_kg / effectiveDailyRate
                    if (daysLeft <= 2.0) {
                        val remStr = String.format(Locale.US, "%.1f", batch.remaining_kg)
                        val daysStr = String.format(Locale.US, "%.1f", daysLeft)
                        val rateStr = String.format(Locale.US, "%.1f", effectiveDailyRate)
                        val msg = "${batch.name} has $remStr kg left (~${daysStr}d remaining at $rateStr kg/day). Mix a new batch soon!"
                        postCriticalNotification(
                            context = context,
                            dedupKey = "batch_low2d_${batch.id}",
                            notificationId = 3000 + batch.id.toInt(),
                            title = "Low Mixed Feed (~${daysStr}d left): ${batch.name}",
                            body = msg,
                            targetRoute = "feed"
                        )
                        val existingAlert = db.alertDao().getActiveAlertByKeyword("Low Feed", batch.name)
                        if (existingAlert == null) {
                            db.alertDao().insertAlert(
                                AlertEntity(
                                    type = "Low Feed",
                                    priority = "Critical",
                                    related_batch_id = batch.id,
                                    message = msg,
                                    created_date = nowMs
                                )
                            )
                        }
                    }
                }
            }

            // If batches exist and ALL are depleted (<= 0.01 kg), pop up depletion warning
            val hasCompleteFeedIngredient = db.feedDao().getAllIngredientsSync()
                .any { it.stock_kg > 0.01 && !AutoFeedingEngine.isMicroAdditiveIngredient(it) }
            if (allBatches.isNotEmpty() && activeBatches.isEmpty() && !hasCompleteFeedIngredient) {
                val latestDepleted = allBatches.first()
                val msg = "${latestDepleted.name} is depleted (0.0 kg left) and no other mixed batch is ready for your ${activePigs.size} active pig(s)."
                postCriticalNotification(
                    context = context,
                    dedupKey = "batch_all_depleted_${latestDepleted.id}",
                    notificationId = 3500 + latestDepleted.id.toInt(),
                    title = "Mixed Feed DEPLETED - 0 kg Ready",
                    body = msg,
                    targetRoute = "feed"
                )
                val existingAlert = db.alertDao().getActiveAlertByKeyword("Low Feed", "depleted")
                if (existingAlert == null) {
                    db.alertDao().insertAlert(
                        AlertEntity(
                            type = "Low Feed",
                            priority = "Critical",
                            related_batch_id = latestDepleted.id,
                            message = msg,
                            created_date = nowMs
                        )
                    )
                }
            }
        }

        // 3. Surface any newly active Critical alerts (Mortality Spike, Withdrawal Active)
        val criticalAlerts = db.alertDao().getActiveAlertsSync(nowMs).filter { it.priority == "Critical" }
        criticalAlerts
            .filter { it.type == "Mortality Spike" || it.type == "Withdrawal Active" }
            .take(2)
            .forEach { alert ->
                postCriticalNotification(
                    context = context,
                    dedupKey = "crit_alert_${alert.id}",
                    notificationId = 4000 + alert.id.toInt(),
                    title = "Critical Farm Alert: ${alert.type}",
                    body = alert.message,
                    targetRoute = "alerts"
                )
            }

        // 4. Daily summary notification if any vaccinations are overdue (honors alertVaccination)
        if (settings.alertVaccination && activePigs.isNotEmpty()) {
            val activePregs = db.breedingDao().getActivePregnanciesSync()
            val healthEvents = db.healthDao().getAllEventsSync()
            val vaccReport = VaccinationEngine.evaluateHerd(activePigs, activePregs, healthEvents, nowMs)
            if (vaccReport.overdueProtocolCount > 0) {
                val topNames = vaccReport.protocols
                    .filter { it.overdueItems.isNotEmpty() }
                    .take(2)
                    .joinToString(", ") { it.protocol.shortName }
                val suffix = if (vaccReport.overdueProtocolCount > 2) " +${vaccReport.overdueProtocolCount - 2} more" else ""
                postCriticalNotification(
                    context = context,
                    dedupKey = "vacc_overdue_summary",
                    notificationId = 5000,
                    title = "Vaccinations Overdue (${vaccReport.overdueDoseCount} doses)",
                    body = "$topNames$suffix overdue. Tap to view recommendations and log doses.",
                    targetRoute = "health?tab=1"
                )
            }
        }
    }
}
