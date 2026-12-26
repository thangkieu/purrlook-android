package com.thangkieu.purrlook.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.thangkieu.purrlook.data.LunarCalendar
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** Copies your lunar events into the phone's calendar, even if you leave the app straight after a change. */
class LunarCalendarWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        LunarCalendar.sync(applicationContext)
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("LunarCalendar", "Couldn't update the phone's calendar", e)
        // The weekly run tries again later.
        if (runAttemptCount < 3) Result.retry() else Result.success()
    }

    companion object {
        /** After a change to your events or the switch. */
        fun now(context: Context) {
            WorkManager.getInstance(context)
                .enqueueUniqueWork("lunar-calendar-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<LunarCalendarWorker>().build())
        }

        /** Once a week, so a new year is filled in when the time comes. Does nothing while the switch is off. */
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "lunar-calendar", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<LunarCalendarWorker>(7, TimeUnit.DAYS).build(),
            )
        }
    }
}
