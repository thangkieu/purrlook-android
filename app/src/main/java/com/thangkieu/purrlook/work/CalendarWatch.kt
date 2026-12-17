package com.thangkieu.purrlook.work

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.provider.CalendarContract
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.thangkieu.purrlook.data.PhoneCalendar
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.LunarWidget
import com.thangkieu.purrlook.widgets.LunarWidgetReceiver
import java.time.Duration

/**
 * Redraws Lịch âm when the phone's calendar changes. Android runs it after a change, usually within a
 * minute or two; it then waits for the next change. Only while phone events are on and a Lịch âm widget is placed.
 */
object CalendarWatch {
    private const val NAME = "calendar-watch"

    suspend fun schedule(context: Context, fromWorker: Boolean = false) {
        val state = Store.get(context)
        val widgets = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, LunarWidgetReceiver::class.java)).isNotEmpty()
        val manager = WorkManager.getInstance(context)
        if (!state.phoneEvents || !PhoneCalendar.allowed(context) || !widgets) {
            if (!fromWorker) manager.cancelUniqueWork(NAME)
            return
        }
        val request = OneTimeWorkRequestBuilder<CalendarWatchWorker>()
            .setConstraints(
                Constraints.Builder()
                    .addContentUriTrigger(CalendarContract.CONTENT_URI, true)
                    .setTriggerContentUpdateDelay(Duration.ofSeconds(10))
                    .setTriggerContentMaxDelay(Duration.ofMinutes(2))
                    .build(),
            )
            .build()
        // From the running watcher, queue the next one after it; otherwise keep one that already waits.
        manager.enqueueUniqueWork(NAME, if (fromWorker) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP, request)
    }
}

class CalendarWatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        PhoneCalendar.forget()
        runCatching { LunarWidget().updateAll(applicationContext) }
        CalendarWatch.schedule(applicationContext, fromWorker = true)
        return Result.success()
    }
}
