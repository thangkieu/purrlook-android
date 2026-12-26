package com.thangkieu.purrlook.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.thangkieu.purrlook.data.DriveBackup
import java.util.concurrent.TimeUnit

/**
 * Backs up to Google Drive while Auto Backup is on, and once when a backup waited for Wi-Fi. It looks every day whether
 * the weekly backup is due, so a day without Wi-Fi or with a problem puts it off by a day, not a week.
 */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = when {
        if (inputData.getBoolean(WAITED, false)) DriveBackup.afterWaiting(applicationContext) else DriveBackup.weekly(applicationContext) -> Result.success()
        runAttemptCount < 3 -> Result.retry()
        // Tomorrow's run tries again.
        else -> Result.success()
    }

    companion object {
        private const val DAILY = "drive-backup"
        private const val ONCE = "drive-backup-once"
        private const val WAITED = "waited"

        /** The first run comes a day later: this is called just after a backup. Calling it again only changes the network it needs. */
        fun schedule(context: Context, wifiOnly: Boolean) {
            val rules = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true).build()
            val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(1, TimeUnit.DAYS).setConstraints(rules).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        /** Runs once, as soon as the phone is on Wi-Fi. */
        fun onWifi(context: Context) {
            val request = OneTimeWorkRequestBuilder<BackupWorker>()
                .setInputData(workDataOf(WAITED to true))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build()).build()
            WorkManager.getInstance(context).enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, request)
        }

        fun stopDaily(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(DAILY)
        }

        fun stop(context: Context) {
            stopDaily(context)
            WorkManager.getInstance(context).cancelUniqueWork(ONCE)
        }
    }
}
