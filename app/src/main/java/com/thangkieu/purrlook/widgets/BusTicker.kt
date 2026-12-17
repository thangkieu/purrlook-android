package com.thangkieu.purrlook.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.glance.appwidget.updateAll
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Keeps the bus widget's "4 min" right between data refreshes. LTA's times stay as they are; only the
 * minutes counted from now move. A timer wakes when a minute on show changes, or every 20 seconds at most,
 * and redraws the widget only when a number changed. It doesn't wake the phone: while the screen is off
 * it waits, and runs once the phone is in use again.
 */
object BusTicker {
    /** The time the bus widget counts minutes from. */
    val now = MutableStateFlow(System.currentTimeMillis())

    private const val ACTION = "com.thangkieu.purrlook.BUS_TICK"
    private const val MAX_WAIT = 20_000L
    private var lastShown: List<Int>? = null

    /** Minutes each bus would show now, to tell whether a redraw would change anything. */
    private fun shown(state: AppState, at: Long): List<Int> =
        state.arrivals.values.flatten().flatMap { s -> s.arrivals.filter { it > at - 60_000 }.map { ((it - at) / 60_000.0).toInt() } }

    private fun alarm(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        77,
        Intent(context, BusTickReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun hasWidgets(context: Context) =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, TransitWidgetReceiver::class.java)).isNotEmpty()

    /** Sets the next tick, or stops ticking when there is no bus widget or no bus left to count down. */
    fun schedule(context: Context, state: AppState) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val at = System.currentTimeMillis()
        val change = Format.nextMinuteChange(state.arrivals.values.flatten().flatMap { it.arrivals }, at)
        if (change == null || !hasWidgets(context)) {
            manager.cancel(alarm(context))
            return
        }
        val wait = (change - at).coerceIn(1_000L, MAX_WAIT)
        // Not a wake-up alarm: it never wakes a sleeping phone.
        manager.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + wait, alarm(context))
    }

    /** One tick: redraw the bus widgets if a minute on show changed, then set the next tick. */
    suspend fun tick(context: Context) {
        val state = Store.get(context)
        val at = System.currentTimeMillis()
        val minutes = shown(state, at)
        if (minutes != lastShown) {
            lastShown = minutes
            now.value = at
            runCatching { TransitWidget().updateAll(context) }
        }
        schedule(context, state)
    }

    /** Before a full redraw: count from this moment. */
    fun touch() {
        now.value = System.currentTimeMillis()
        lastShown = null
    }
}

class BusTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                BusTicker.tick(context)
            } finally {
                pending.finish()
            }
        }
    }
}
