package com.thangkieu.purrlook.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.BusService
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.Lta
import com.thangkieu.purrlook.core.Place
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.work.Refresh
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Trains and buses at one place: next buses (live, as clock times) and MRT line alerts. */
class TransitWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(-1)
        val first = Store.get(context)
        provideContent {
            val state by Store.data(context).collectAsState(initial = first)
            CompositionLocalProvider(LocalPalette provides Palette(state.themeMode)) {
                TransitContent(state, state.placeFor(widgetId))
            }
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val WIDE = DpSize(250.dp, 110.dp)
    }
}

class TransitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TransitWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Refresh.schedule(context)
        Refresh.now(context)
    }
}

private val clock = DateTimeFormatter.ofPattern("h:mm")

/** Bus times as clock times, because a widget can't count down minutes between updates. */
internal fun busTimes(service: BusService, now: Long, max: Int): String {
    val times = service.arrivals.filter { it > now - 60_000 }.take(max)
    if (times.isEmpty()) return "–"
    return times.joinToString(" · ") { clock.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }
}

internal data class BusRow(val stopName: String, val service: BusService)

internal fun busRows(state: AppState, place: Place): List<BusRow> =
    place.stops.flatMap { stop ->
        state.arrivals[stop.code].orEmpty()
            .filter { it.no !in stop.hidden }
            .map { BusRow(stop.name, it) }
    }

@Composable
private fun TransitContent(state: AppState, place: Place?) {
    val context = LocalContext.current
    val wide = LocalSize.current.width >= TransitWidget.WIDE.width
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Look.background)
            .cornerRadius(24.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .clickable(actionStartActivity(openApp(context, 2))),
    ) {
        if (place == null) {
            Text("Choose a place in Purrlook", style = TextStyle(color = Look.muted, fontSize = 13.sp))
            return@Column
        }
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                place.name,
                style = TextStyle(color = Look.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            RefreshButton()
        }
        Spacer(GlanceModifier.height(4.dp))
        if (wide) WideTransit(state, place) else SmallTransit(state, place)
    }
}

@Composable
private fun ColumnScope.SmallTransit(state: AppState, place: Place) {
    val now = System.currentTimeMillis()
    val rows = busRows(state, place).take(3)
    rows.forEach { row ->
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Bus " + row.service.no, style = TextStyle(color = Look.text, fontSize = 14.sp, fontWeight = FontWeight.Bold), modifier = GlanceModifier.defaultWeight(), maxLines = 1)
            Text(busTimes(row.service, now, 1), style = TextStyle(color = Look.text, fontSize = 14.sp), maxLines = 1)
        }
    }
    if (rows.isEmpty()) EmptyBuses(state, place)
    Spacer(GlanceModifier.defaultWeight())
    LineAlerts(state, place, compact = true)
    Footer(state)
}

@Composable
private fun ColumnScope.WideTransit(state: AppState, place: Place) {
    val now = System.currentTimeMillis()
    val tall = LocalSize.current.height >= 200.dp
    Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            Text("BUSES · LIVE", style = TextStyle(color = Look.muted, fontSize = 11.sp, fontWeight = FontWeight.Medium))
            Spacer(GlanceModifier.height(3.dp))
            val rows = busRows(state, place).take(if (tall) 9 else 4)
            val manyStops = place.stops.size > 1
            rows.forEach { row ->
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(row.service.no, style = TextStyle(color = Look.text, fontSize = 14.sp, fontWeight = FontWeight.Bold), modifier = GlanceModifier.width(44.dp), maxLines = 1)
                    Text(busTimes(row.service, now, 2), style = TextStyle(color = Look.text, fontSize = 13.sp, textAlign = TextAlign.End), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                    if (manyStops) Text(row.stopName, style = TextStyle(color = Look.muted, fontSize = 10.sp), maxLines = 1, modifier = GlanceModifier.width(64.dp))
                }
            }
            if (rows.isEmpty()) EmptyBuses(state, place)
        }
        if (place.lines.isNotEmpty()) {
            Spacer(GlanceModifier.width(12.dp))
            Spacer(GlanceModifier.width(1.dp).fillMaxHeight().background(Look.line))
            Spacer(GlanceModifier.width(12.dp))
            Column(modifier = GlanceModifier.width(104.dp).fillMaxHeight()) {
                Text("MRT · ALERTS", style = TextStyle(color = Look.muted, fontSize = 11.sp, fontWeight = FontWeight.Medium))
                Spacer(GlanceModifier.height(3.dp))
                LineAlerts(state, place, compact = false)
            }
        }
    }
    Footer(state)
}

@Composable
private fun EmptyBuses(state: AppState, place: Place) {
    val text = when {
        place.stops.isEmpty() -> "Add bus stops in Purrlook"
        state.ltaKey.isBlank() -> "Add your LTA key in Purrlook"
        state.transitUpdatedAt == 0L -> "Tap ↻ to load buses"
        else -> "No buses right now"
    }
    Text(text, style = TextStyle(color = Look.muted, fontSize = 12.sp), maxLines = 2)
}

@Composable
private fun LineAlerts(state: AppState, place: Place, compact: Boolean) {
    if (place.lines.isEmpty()) return
    val hit = Lta.affects(state.lineStatus, place.lines)
    if (state.lineStatus == null) {
        Text("Alerts not loaded", style = TextStyle(color = Look.muted, fontSize = 12.sp), maxLines = 1)
    } else if (hit.isEmpty()) {
        Text("No line alerts", style = TextStyle(color = Look.muted, fontSize = 12.sp), maxLines = 1)
    } else if (compact) {
        Text("Alert: " + hit.joinToString(", "), style = TextStyle(color = Look.alert, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    } else {
        hit.forEach { line ->
            Text("${Lta.LINES[line] ?: line}: disrupted", style = TextStyle(color = Look.alert, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 2)
        }
    }
}

@Composable
private fun Footer(state: AppState) {
    val text = when {
        state.transitError != null -> state.transitError
        state.transitUpdatedAt == 0L -> " "
        else -> "Updated " + Format.clock(state.transitUpdatedAt)
    }
    Text(text, style = TextStyle(color = if (state.transitError != null) Look.alert else Look.muted, fontSize = 11.sp), maxLines = 1)
}
