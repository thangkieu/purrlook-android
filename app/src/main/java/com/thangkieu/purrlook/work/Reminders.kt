package com.thangkieu.purrlook.work

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.thangkieu.purrlook.MainActivity
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Chay
import com.thangkieu.purrlook.core.Reminder
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.PhoneLunar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The Lịch âm reminders: 8 PM the evening before and 8 AM on each vegetarian day and each lunar event.
 * One alarm is set, for the next reminder; when it goes off it shows every reminder due then and sets
 * the one after. The alarm is exact, so it comes on time even while the phone sleeps.
 */
object Reminders {
    const val CHANNEL = "lunar"
    private const val ACTION = "com.thangkieu.purrlook.LUNAR_REMINDER"
    private const val EXTRA_AT = "at"
    const val LUNAR_TAB = 3

    fun all(state: AppState, now: LocalDateTime): List<Reminder> =
        Chay.reminders(PhoneLunar, now, state.chaySet, state.chayDays, state.chayEve, state.chayDay, state.lunarEvents)

    /** Sets the alarm for the next reminder, or clears it when there is none. */
    suspend fun schedule(context: Context) {
        val app = context.applicationContext
        val next = all(Store.get(app), LocalDateTime.now()).firstOrNull()
        val alarms = app.getSystemService(AlarmManager::class.java) ?: return
        val old = pending(app, 0L, PendingIntent.FLAG_NO_CREATE)
        if (old != null) {
            alarms.cancel(old)
            old.cancel()
        }
        if (next == null) return
        val at = next.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val intent = pending(app, at, PendingIntent.FLAG_UPDATE_CURRENT)!!
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    fun scheduleSoon(context: Context) {
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch { runCatching { schedule(app) } }
    }

    internal fun pending(context: Context, at: Long, flags: Int): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(ACTION).putExtra(EXTRA_AT, at)
        return PendingIntent.getBroadcast(context, 7, intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    /** True when Android lets Purr Widgets show notifications. */
    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun channel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Lịch âm", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Ngày ăn chay và sự kiện âm lịch"
                },
            )
        }
    }

    /** Shows every reminder due at [at] (milliseconds). */
    internal suspend fun fire(context: Context, at: Long) {
        val state = Store.get(context)
        val time = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault())
        // The reminders this alarm was set for: those due at its minute, and not ones still to come.
        val due = all(state, time.minusMinutes(1)).filter {
            !it.at.isAfter(time.plusMinutes(1)) && !it.at.isAfter(LocalDateTime.now().plusMinutes(1))
        }
        if (due.isEmpty() || !allowed(context)) return
        channel(context)
        val open = PendingIntent.getActivity(
            context, 8,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, LUNAR_TAB).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        for (r in due) {
            val (title, text) = Chay.words(r, state.chaySet)
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notif_lunar)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            runCatching { NotificationManagerCompat.from(context).notify(r.notificationId, n) }
        }
    }
}

/** The alarm for a reminder, and the phone restarting or its clock changing, which clear or move alarms. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val at = intent.getLongExtra("at", 0L)
                if (at > 0) runCatching { Reminders.fire(app, at) }
                runCatching { Reminders.schedule(app) }
            } finally {
                done.finish()
            }
        }
    }
}
