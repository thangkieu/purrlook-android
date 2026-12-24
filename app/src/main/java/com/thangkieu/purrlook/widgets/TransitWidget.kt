package com.thangkieu.purrlook.widgets

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.size
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.BusGrid
import com.thangkieu.purrlook.core.BusService
import com.thangkieu.purrlook.core.Favs
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.core.Lta
import com.thangkieu.purrlook.core.Place
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.work.Kind
import com.thangkieu.purrlook.work.Refresh

/** Trains and buses at one place: next buses (live, minutes until each arrives) and, if you picked lines, MRT line alerts. */
class TransitWidget : GlanceAppWidget() {
    // Exact, so the grid knows the real size and fits as many buses as there is room for.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(-1)
        val first = Store.get(context)
        BusTicker.now.value = maxOf(BusTicker.now.value, System.currentTimeMillis())
        BusTicker.schedule(context, first)
        provideContent {
            val state by Store.data(context).collectAsState(initial = first)
            val now by BusTicker.now.collectAsState()
            CompositionLocalProvider(LocalPalette provides Palette(state.lookFor(widgetId), state.backdropFor(widgetId))) {
                TransitContent(state, state.placeFor(widgetId), now, widgetId)
            }
        }
    }
}

class TransitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TransitWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Refresh.schedule(context)
        Refresh.now(context, Kind.Buses)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        forget(context, appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        // The last bus widget is gone: stop counting down.
        BusTicker.schedule(context, AppState())
    }
}

/** Minutes until each bus, like "2 · 9 min", with "Arr" for a bus due within the minute, the same rule as the app. */
internal fun busTimes(service: BusService, now: Long, max: Int): String = Format.arrivalsShort(service.arrivals, now, max)

@Composable
private fun TransitContent(state: AppState, place: Place?, now: Long, widgetId: Int) {
    val context = LocalContext.current
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Look.background)
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(actionStartActivity(openApp(context, 2))),
    ) {
        if (place == null) {
            Text("Choose a place in Purr Widgets", style = TextStyle(color = Look.muted, fontSize = 13.sp))
            return@Column
        }
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                place.name,
                style = TextStyle(color = Look.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            // A saved place gets a button for buses near where you are now. Near me already is that.
            if (place.id != AppState.NEAR_ME) {
                NearbyButton(place.id, labelled = nearLabelFits(LocalSize.current.width.value, context.nameWidth(place.name), context.labelWidth(NEAR_LABEL)))
                Spacer(GlanceModifier.width(6.dp))
            }
            RefreshButton(nearMe = place.id == AppState.NEAR_ME, busy = state.busy(Kind.Buses.key))
        }
        Spacer(GlanceModifier.height(4.dp))
        Buses(state, place, now, widgetId)
        Spacer(GlanceModifier.defaultWeight())
        // MRT alerts only when you picked lines for this place.
        if (place.lines.isNotEmpty()) LineAlerts(state, place)
        Footer(state, place)
    }
}

/**
 * Buses in columns: two once the widget is wide enough. With several stops, each stop sits in its own
 * column with its buses under it, and a stop with few buses leaves room for the next stop below.
 */
@Composable
private fun Buses(state: AppState, place: Place, now: Long, widgetId: Int) {
    val size = LocalSize.current
    val cols = if (size.width >= 200.dp) 2 else 1
    // Inner width after the padding and the gap between columns.
    val cellWidth = (size.width.value - 28 - (cols - 1) * 16) / cols
    val times = if (cellWidth >= 150) 2 else 1
    // Header 32dp, footer 16dp, alert line 18dp, padding 24dp; a bus or a stop name takes about 32dp with its gap.
    val used = 32 + 16 + 24 + (if (place.lines.isNotEmpty()) 18 else 0)
    val maxLines = ((size.height.value - used) / 32).toInt().coerceIn(1, 9)
    // Favourites first at each stop, in the order you starred them.
    val groups = place.stops.map { stop ->
        stop.name to Favs.order(state.arrivals[stop.code].orEmpty().filter { it.no !in stop.hidden }, state.favBuses)
            .map { WidgetBus(stop.code, it) }
    }
    val marked = state.busMark[widgetId]
    val columns = BusGrid.columns(groups, cols, maxLines, headings = place.stops.size > 1)
    if (BusGrid.shown(columns) == 0) {
        EmptyBuses(state, place)
        return
    }
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        columns.forEachIndexed { c, lines ->
            if (c > 0) Spacer(GlanceModifier.width(16.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                lines.forEachIndexed { i, line ->
                    when (line) {
                        is BusGrid.Heading -> Text(
                            line.stop,
                            style = TextStyle(color = Look.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            // Space above a stop that sits under another one.
                            modifier = GlanceModifier.padding(top = if (i == 0) 0.dp else 10.dp, bottom = 2.dp),
                        )
                        is BusGrid.Bus -> BusCell(
                            line.item.bus,
                            now,
                            times,
                            fav = line.item.bus.no in state.favBuses,
                            key = Favs.rowKey(line.item.stop, line.item.bus.no),
                            marked = marked == Favs.rowKey(line.item.stop, line.item.bus.no),
                            look = state.lookFor(widgetId),
                        )
                    }
                }
            }
        }
    }
}

/** One bus on the widget, with the stop it is at, so a tap can highlight that row only. */
private data class WidgetBus(val stop: String, val bus: BusService)

/**
 * One bus: icon, number, a small heart for a favourite, then its times at the right edge. Tap the row to
 * give it a light band, tap again to clear. While the bus is arriving the number and "Arr" turn red, only
 * "Arr" is bold, and the row's light red band fades gently in and out: Glance can't animate, so behind the
 * row sits a small classic view that the launcher crossfades.
 */
@Composable
private fun BusCell(bus: BusService, now: Long, times: Int, fav: Boolean, key: String, marked: Boolean, look: ThemeMode) {
    val context = LocalContext.current
    var cell = GlanceModifier.fillMaxWidth().height(30.dp).cornerRadius(8.dp)
    if (marked) cell = cell.background(Look.mark)
    val afterArr = Format.afterArr(bus.arrivals, now, times)
    val arriving = afterArr != null
    Box(modifier = cell.clickable(actionRunCallback<MarkBusCallback>(actionParametersOf(MarkBusCallback.KEY to key)))) {
        if (arriving) AndroidRemoteViews(arrRowViews(context, look), modifier = GlanceModifier.fillMaxSize())
        Row(
            modifier = GlanceModifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val doubleDeck = bus.nextType(now) == "DD"
            Image(
                provider = ImageProvider(if (doubleDeck) R.drawable.ic_bus_dd else R.drawable.ic_bus),
                contentDescription = if (doubleDeck) "Double decker" else null,
                colorFilter = ColorFilter.tint(Look.bus),
                modifier = GlanceModifier.size(20.dp),
            )
            Spacer(GlanceModifier.width(6.dp))
            Text(
                bus.no,
                style = TextStyle(color = if (arriving) Look.arrText else Look.text, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            if (fav) {
                Spacer(GlanceModifier.width(3.dp))
                Image(
                    provider = ImageProvider(R.drawable.ic_heart),
                    contentDescription = "Favourite",
                    colorFilter = ColorFilter.tint(Look.fav),
                    modifier = GlanceModifier.size(12.dp),
                )
            }
            Spacer(GlanceModifier.width(6.dp))
            // Every row's times end at the same right edge.
            if (afterArr == null) {
                Text(
                    busTimes(bus, now, times),
                    style = TextStyle(color = Look.text, fontSize = 15.sp, textAlign = TextAlign.End),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
            } else if (afterArr.isEmpty()) {
                // Laid out like the plain times above. In a row of its own, "Arr" could end short of the edge
                // after an update.
                Text(
                    "Arr",
                    style = TextStyle(color = Look.arrText, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
            } else {
                Row(modifier = GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.End, verticalAlignment = Alignment.CenterVertically) {
                    Text("Arr", style = TextStyle(color = Look.arrText, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Text(afterArr, style = TextStyle(color = Look.text, fontSize = 15.sp), maxLines = 1)
                }
            }
        }
    }
}

/** The gently fading band. On System its colours are the layout's own, which follow the phone's light or dark theme. */
private fun arrRowViews(context: Context, look: ThemeMode): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_arr_row)
    when (look) {
        ThemeMode.Light -> {
            views.setInt(R.id.arr_on, "setBackgroundResource", R.drawable.w_arr_row_light)
            views.setInt(R.id.arr_off, "setBackgroundResource", R.drawable.w_arr_row_soft_light)
        }
        ThemeMode.Dark -> {
            views.setInt(R.id.arr_on, "setBackgroundResource", R.drawable.w_arr_row_dark)
            views.setInt(R.id.arr_off, "setBackgroundResource", R.drawable.w_arr_row_soft_dark)
        }
        ThemeMode.System -> Unit
    }
    return views
}

/** A tap on a bus row: highlight it on this widget, or clear it when it was already highlighted. */
class MarkBusCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val key = parameters[KEY] ?: return
        val id = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }.getOrNull() ?: return
        Store.update(context) { st ->
            st.copy(busMark = if (st.busMark[id] == key) st.busMark - id else st.busMark + (id to key))
        }
        TransitWidget().update(context, glanceId)
    }

    companion object {
        val KEY = ActionParameters.Key<String>("bus_row")
    }
}

@Composable
private fun EmptyBuses(state: AppState, place: Place) {
    val text = when {
        place.id == AppState.NEAR_ME && state.nearAt == 0L -> "Tap ↻ to show buses near you"
        place.id == AppState.NEAR_ME && place.stops.isEmpty() -> if (state.nearNote != null) " " else "Tap ↻ to show buses near you"
        place.stops.isEmpty() -> "Add bus stops in Purr Widgets"
        state.ltaKey.isBlank() -> "Add your LTA key in Purr Widgets"
        state.transitUpdatedAt == 0L -> "Tap ↻ to load buses"
        else -> "No buses right now"
    }
    Text(text, style = TextStyle(color = Look.muted, fontSize = 12.sp), maxLines = 2)
}

@Composable
private fun LineAlerts(state: AppState, place: Place) {
    val hit = Lta.affects(state.lineStatus, place.lines)
    when {
        state.lineStatus == null -> Text("MRT alerts not loaded", style = TextStyle(color = Look.muted, fontSize = 12.sp), maxLines = 1)
        hit.isEmpty() -> Text("MRT: no alerts on your lines", style = TextStyle(color = Look.muted, fontSize = 12.sp), maxLines = 1)
        else -> Text(
            "MRT alert: " + hit.joinToString(", ") { Lta.LINES[it] ?: it },
            style = TextStyle(color = Look.alert, fontSize = 12.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

@Composable
private fun Footer(state: AppState, place: Place) {
    val near = place.id == AppState.NEAR_ME
    val text = when {
        near && state.nearNote != null -> state.nearNote
        state.transitError != null -> state.transitError
        state.transitUpdatedAt == 0L -> " "
        else -> "Updated " + Format.clock(state.transitUpdatedAt)
    }
    val warn = (near && state.nearNote != null && !state.nearNote.endsWith("…")) || (!(near && state.nearNote != null) && state.transitError != null)
    Text(text, style = TextStyle(color = if (warn) Look.alert else Look.muted, fontSize = 11.sp), maxLines = 1)
}

private const val NEAR_LABEL = "Near me"

/** The Near me pill around its words: 8dp before the 18dp icon, 4dp between, 10dp after the words. */
private const val NEAR_PILL = 8 + 18 + 4 + 10

/**
 * Whether the Near me button has room for its words, all widths in dp. The place's name keeps its full width,
 * or 72dp if it is longer; the rest goes to the card's padding, the gap and ↻.
 */
internal fun nearLabelFits(widget: Float, name: Float, label: Float): Boolean =
    widget - 28 - 6 - 30 - NEAR_PILL - label >= minOf(name, 72f)

private fun Context.nameWidth(text: String) = textWidth(text, 13f)

private fun Context.labelWidth(text: String) = textWidth(text, labelSp())

/** The Near me words: 12sp, held to 18dp tall letters at the largest phone text sizes so the 30dp pill never cuts them. */
private fun Context.labelSp(): Float {
    val metrics = resources.displayMetrics
    val dp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, metrics) / metrics.density
    return 12f * minOf(1f, 18f / dp)
}

/** How wide bold [text] is in dp at the phone's text size, with a little to spare as the launcher's font can be wider. */
private fun Context.textWidth(text: String, sp: Float): Float {
    val metrics = resources.displayMetrics
    val paint = Paint().apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
    }
    return paint.measureText(text) / metrics.density * 1.08f
}

/**
 * Opens the "Buses near me" sheet. Filled green like the app's own main buttons: a pill with the words when
 * there is room, else a 30dp circle like ↻ with the icon alone.
 */
@Composable
private fun NearbyButton(placeId: String, labelled: Boolean) {
    val context = LocalContext.current
    val open = Intent(context, NearbyActivity::class.java)
        .putExtra(NearbyActivity.EXTRA_PLACE, placeId)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    val button = GlanceModifier.height(30.dp).cornerRadius(15.dp).background(Look.accent).clickable(actionStartActivity(open))
    Row(
        modifier = if (labelled) button.padding(start = 8.dp, end = 10.dp) else button.width(30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_near),
            // With the words beside it, the icon would only make a screen reader say it twice.
            contentDescription = if (labelled) null else "Buses near me",
            colorFilter = ColorFilter.tint(Look.onAccent),
            modifier = GlanceModifier.size(18.dp),
        )
        if (labelled) {
            Spacer(GlanceModifier.width(4.dp))
            Text(NEAR_LABEL, style = TextStyle(color = Look.onAccent, fontSize = context.labelSp().sp, fontWeight = FontWeight.Bold), maxLines = 1)
        }
    }
}
