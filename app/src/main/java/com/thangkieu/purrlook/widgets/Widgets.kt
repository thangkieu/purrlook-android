package com.thangkieu.purrlook.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.activity.enableEdgeToEdge
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.lock.LockWidgetProvider
import com.thangkieu.purrlook.work.Refresh
import kotlinx.coroutines.launch

object Widgets {
    /** Redraws every Purrlook widget on the home screen with the newest saved data. */
    suspend fun redraw(context: Context) {
        runCatching { StocksWidgetReceiver.refreshCards(context) }
        BusTicker.touch()
        runCatching { TransitWidget().updateAll(context) }
        runCatching { BusTicker.schedule(context, Store.get(context)) }
        runCatching { PhotoWidgetProvider.refresh(context) }
    }

    /** After a theme change: recolour every widget. */
    suspend fun restyle(context: Context) {
        runCatching { StocksWidgetReceiver.restyle(context, Store.get(context)) }
        runCatching { TransitWidget().updateAll(context) }
        runCatching { LockWidgetProvider.updateAll(context, Store.get(context)) }
        runCatching { LunarWidget().updateAll(context) }
    }

    fun photoIds(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, PhotoWidgetProvider::class.java))
}

/**
 * No open or close animation for a see-through screen started from a widget. Some phones animate the
 * opening as a frame filled with the screen's background, which shows as a black box over the home screen.
 */
@Suppress("DEPRECATION")
internal fun android.app.Activity.skipTransition(opening: Boolean) {
    if (android.os.Build.VERSION.SDK_INT >= 34) {
        overrideActivityTransition(
            if (opening) android.app.Activity.OVERRIDE_TRANSITION_OPEN else android.app.Activity.OVERRIDE_TRANSITION_CLOSE,
            0, 0, android.graphics.Color.TRANSPARENT,
        )
    } else {
        overridePendingTransition(0, 0)
    }
}

/**
 * A see-through screen over the home screen draws under clear status and navigation bars. Left to the
 * phone, those bars were painted black, which showed as a black band at the top that slid down with the sheet.
 */
internal fun androidx.activity.ComponentActivity.seeThroughBars() {
    val clear = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = clear, navigationBarStyle = clear)
}

/** Forgets the album, place and style kept for widgets that were removed. */
internal fun forget(context: Context, ids: IntArray) {
    if (ids.isEmpty()) return
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
        runCatching { Store.update(context) { it.withoutWidgets(ids.toList()) } }
    }
}

/** The refresh button on a widget: fetch now instead of waiting for the next 15-minute update. */
class RefreshCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Refresh.now(context)
    }
}
