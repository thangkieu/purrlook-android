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
import com.thangkieu.purrlook.work.Kind
import com.thangkieu.purrlook.work.Refresh
import kotlinx.coroutines.launch

object Widgets {
    /**
     * Redraws the stock and bus widgets that [kind] covers with the newest saved data. Photo widgets are
     * left out: redrawing one starts it again at its first photo, so they redraw only from [redrawPhotos].
     */
    suspend fun redraw(context: Context, kind: Kind = Kind.All) {
        if (kind.stocks) runCatching { StocksWidgetReceiver.refreshCards(context) }
        if (kind.buses) {
            BusTicker.touch()
            runCatching { TransitWidget().updateAll(context) }
            runCatching { BusTicker.schedule(context, Store.get(context)) }
        }
        if (kind.weather) runCatching { WeatherWidget().updateAll(context) }
    }

    /** After a change to albums or photo settings: redraw the photo widgets too. */
    suspend fun redrawPhotos(context: Context) {
        runCatching { PhotoWidgetProvider.refresh(context) }
    }

    /** After a theme change: recolour every widget. */
    suspend fun restyle(context: Context) {
        runCatching { StocksWidgetReceiver.restyle(context, Store.get(context)) }
        runCatching { TransitWidget().updateAll(context) }
        runCatching { LockWidgetProvider.updateAll(context, Store.get(context)) }
        runCatching { LunarWidget().updateAll(context) }
        runCatching { TicTacWidget().updateAll(context) }
        runCatching { WeatherWidget().updateAll(context) }
        runCatching { PetWidget().updateAll(context) }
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

/** Forgets the album, place, style and game kept for widgets that were removed. */
internal fun forget(context: Context, ids: IntArray) {
    if (ids.isEmpty()) return
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
        runCatching { Store.update(context) { it.withoutWidgets(ids.toList()) } }
    }
}

/** ↻ on a bus or weather widget: fetch now instead of waiting for the next 15-minute update. */
class RefreshCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Refresh.tap(context, Kind.of(parameters[KIND]).takeIf { it != Kind.All } ?: Kind.Buses)
    }

    companion object {
        val KIND = ActionParameters.Key<String>("kind")
    }
}
