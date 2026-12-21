package com.phms.app

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.phms.app.data.local.database.AppDatabase
import com.phms.app.data.repository.PHMSRepository
import com.phms.app.data.repository.SettingsRepository
import com.phms.app.worker.DailyAlertWorker
import java.util.concurrent.TimeUnit

class PHMSApplication : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var repository: PHMSRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        repository = PHMSRepository(database)
        settingsRepository = SettingsRepository(this)
        com.phms.app.notifications.FarmNotificationHelper.ensureChannel(this)
        scheduleDailyAlertWorker()
    }

    private fun scheduleDailyAlertWorker() {
        // Run twice daily (12h) so Android Doze / OEM battery drift cannot skip a calendar day;
        // AutoFeedingEngine deduplicates per day and catches up any missed days safely.
        val dailyRequest = PeriodicWorkRequestBuilder<DailyAlertWorker>(12, TimeUnit.HOURS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "PHMSDailyAlertWorker",
            ExistingPeriodicWorkPolicy.UPDATE,
            dailyRequest
        )
    }
}
