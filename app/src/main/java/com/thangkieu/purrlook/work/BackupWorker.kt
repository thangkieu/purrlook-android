package com.thangkieu.purrlook.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.thangkieu.purrlook.data.DriveBackup
import java.util.concurrent.TimeUnit

/** Backs up to Google Drive once a day while it's switched on in Settings. */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = when {
        DriveBackup.daily(applicationContext) -> Result.success()
        runAttemptCount < 3 -> Result.retry()
        // Tomorrow's run tries again.
        else -> Result.success()
    }

    companion object {
        private const val NAME = "drive-backup"

        /** The first run comes a day later: this is called just after a backup. */
        fun schedule(context: Context) {
            val rules = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()
            val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(1, TimeUnit.DAYS).setConstraints(rules).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun stop(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
