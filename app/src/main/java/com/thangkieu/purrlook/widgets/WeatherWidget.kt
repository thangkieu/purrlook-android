package com.thangkieu.purrlook.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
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
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.Nea
import com.thangkieu.purrlook.core.Sky
import com.thangkieu.purrlook.core.WeatherSpot
import com.thangkieu.purrlook.core.partOfDay
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.work.Kind
import com.thangkieu.purrlook.work.Refresh
import kotlin.math.roundToInt

/**
 * Rain and heat for one area, from NEA: the next 2 hours, the temperature now, the heat stress level,
 * and in bigger sizes today by part of the day and the next 4 days. Small, wide and tall layouts.
 */
class WeatherWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(-1)
        val first = Store.get(context)
        provideContent {
            val state by Store.data(context).collectAsState(initial = first)
            CompositionLocalProvider(LocalPalette provides Palette(state.lookFor(widgetId), state.backdropFor(widgetId))) {
                WeatherContent(state, widgetId)
            }
        }
    }
}

class WeatherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Refresh.schedule(context)
        Refresh.now(context, Kind.Weather)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        forget(context, appWidgetIds)
    }
}

/** Which picture goes with a sky. */
internal fun skyIcon(sky: Sky): Int = when (sky) {
    Sky.Sun -> R.drawable.ic_wx_sun
    Sky.Moon -> R.drawable.ic_wx_moon
    Sky.Partly -> R.drawable.ic_wx_partly
    Sky.PartlyNight -> R.drawable.ic_wx_partly_night
    Sky.Cloud -> R.drawable.ic_wx_cloud
    Sky.Rain -> R.drawable.ic_wx_rain
    Sky.Thunder -> R.drawable.ic_wx_thunder
}

@Composable
private fun WeatherContent(state: AppState, widgetId: Int) {
    val context = LocalContext.current
    val size = LocalSize.current
    val spot = state.weatherSpot(widgetId)
    val near = (state.widgetArea[widgetId] ?: AppState.NEAR_ME) == AppState.NEAR_ME
    val wide = size.width >= 250.dp
    val tall = wide && size.height >= 280.dp
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Look.background)
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(actionStartActivity(openApp(context, 0))),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    spot?.title ?: "Near me",
                    style = TextStyle(color = Look.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                val updated = state.weather.updatedAt.takeIf { it > 0 && wide }?.let { " · " + Format.clock(it) }.orEmpty()
                Text((spot?.sub ?: "Near me") + updated, style = TextStyle(color = Look.muted, fontSize = 11.sp), maxLines = 1)
            }
            RefreshButton(nearMe = near, busy = state.busy(Kind.Weather.key), kind = Kind.Weather)
        }
        Spacer(GlanceModifier.height(8.dp))
        val words = spot?.area?.let { state.weather.nowcast[it] }
        // A Glance column holds at most 10 parts, so each layout sits in its own columns.
        Column(modifier = GlanceModifier.fillMaxWidth()) { when {
            spot == null -> Note(state.weatherNote ?: "Tap ↻ to find your area")
            state.weather.updatedAt == 0L -> Note(state.weatherError ?: "Tap ↻ to load the weather")
            words == null -> Note("No 2-hour forecast for this area right now")
            tall -> Tall(state, spot, words)
            wide -> Wide(state, spot, words)
            else -> Small(state, spot, words)
        } }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = TextStyle(color = Look.muted, fontSize = 12.sp), maxLines = 3)
}

/** "31°" from the nearest station, or nothing. */
private fun tempNow(state: AppState, spot: WeatherSpot): String? =
    state.weather.nearestTemp(spot.lat, spot.lon)?.value?.roundToInt()?.let { "$it°" }

private fun till(state: AppState): String =
    state.weather.nowcastEnd.takeIf { it > 0 }?.let { "Next 2 h, till " + Format.clock(it) } ?: "Next 2 hours"

private fun todayRange(state: AppState): String? {
    val w = state.weather
    return if (w.low != null && w.high != null) "Today ${w.low}–${w.high}°" else null
}

@Composable
private fun Small(state: AppState, spot: WeatherSpot, words: String) {
    Image(
        provider = ImageProvider(skyIcon(Nea.sky(words))),
        contentDescription = null,
        modifier = GlanceModifier.size(40.dp),
    )
    Spacer(GlanceModifier.height(4.dp))
    Text(Nea.plain(words), style = TextStyle(color = Look.text, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    val now = tempNow(state, spot)
    Text(listOfNotNull("Next 2 h", now?.let { "$it now" }).joinToString(" · "), style = TextStyle(color = Look.muted, fontSize = 11.sp), maxLines = 1)
    Spacer(GlanceModifier.height(6.dp))
    HeatChip(state, spot, showWbgt = false)
}

@Composable
private fun NowRow(state: AppState, spot: WeatherSpot, words: String, icon: Int) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Image(provider = ImageProvider(skyIcon(Nea.sky(words))), contentDescription = null, modifier = GlanceModifier.size(icon.dp))
        Spacer(GlanceModifier.width(10.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(Nea.plain(words), style = TextStyle(color = Look.text, fontSize = 18.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Text(till(state), style = TextStyle(color = Look.muted, fontSize = 12.sp), maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            tempNow(state, spot)?.let {
                Text(it, style = TextStyle(color = Look.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End), maxLines = 1)
            }
            todayRange(state)?.let {
                Text(it, style = TextStyle(color = Look.muted, fontSize = 11.sp, textAlign = TextAlign.End), maxLines = 1)
            }
        }
    }
}

@Composable
private fun Wide(state: AppState, spot: WeatherSpot, words: String) {
    NowRow(state, spot, words, 40)
    Spacer(GlanceModifier.height(10.dp))
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        HeatChip(state, spot, showWbgt = true)
        val next = state.weather.periodsFrom(System.currentTimeMillis()).firstOrNull()
        val region = Nea.region(spot.lat, spot.lon)
        next?.regions?.get(region)?.let { r ->
            Spacer(GlanceModifier.width(8.dp))
            val part = partOfDay(next.start).lowercase().ifBlank { "later" }
            Text(
                "${region.replaceFirstChar { it.uppercase() }}: ${Nea.plain(r).lowercase()} this $part",
                style = TextStyle(color = Look.muted, fontSize = 11.sp),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
        }
    }
}

@Composable
private fun Tall(state: AppState, spot: WeatherSpot, words: String) {
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        NowRow(state, spot, words, 44)
        Spacer(GlanceModifier.height(10.dp))
        HeatChip(state, spot, showWbgt = true)
    }
    val region = Nea.region(spot.lat, spot.lon)
    val periods = state.weather.periodsFrom(System.currentTimeMillis()).filter { region in it.regions }
    if (periods.isNotEmpty()) Column(modifier = GlanceModifier.fillMaxWidth()) {
        Spacer(GlanceModifier.height(12.dp))
        Text(
            "Today in the ${region.replaceFirstChar { it.uppercase() }} region",
            style = TextStyle(color = Look.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(6.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            periods.forEachIndexed { i, p ->
                if (i > 0) Spacer(GlanceModifier.width(6.dp))
                val w = p.regions.getValue(region)
                Column(
                    modifier = GlanceModifier.defaultWeight().cornerRadius(12.dp).background(Look.chip).padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(partOfDay(p.start).ifBlank { "Later" }, style = TextStyle(color = Look.muted, fontSize = 11.sp), maxLines = 1)
                    Image(provider = ImageProvider(skyIcon(Nea.sky(w))), contentDescription = null, modifier = GlanceModifier.size(26.dp))
                    Text(Nea.plain(w), style = TextStyle(color = Look.text, fontSize = 11.sp, textAlign = TextAlign.Center), maxLines = 2)
                }
            }
        }
    }
    val days = state.weather.days.take(4)
    if (days.isNotEmpty()) Column(modifier = GlanceModifier.fillMaxWidth()) {
        Spacer(GlanceModifier.height(12.dp))
        Text("Next 4 days", style = TextStyle(color = Look.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        Spacer(GlanceModifier.height(6.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            days.forEach { d ->
                Column(modifier = GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Nea.shortDay(d.day), style = TextStyle(color = Look.muted, fontSize = 11.sp), maxLines = 1)
                    Image(provider = ImageProvider(skyIcon(Nea.sky(d.text))), contentDescription = Nea.plain(d.text), modifier = GlanceModifier.size(24.dp))
                    val range = if (d.low != null && d.high != null) "${d.low}–${d.high}°" else ""
                    Text(range, style = TextStyle(color = Look.text, fontSize = 12.sp), maxLines = 1)
                }
            }
        }
    }
}

/** NEA's heat stress level at the nearest station: Low, Moderate or High, each in its own colour. */
@Composable
private fun HeatChip(state: AppState, spot: WeatherSpot, showWbgt: Boolean) {
    val heat = state.weather.nearestHeat(spot.lat, spot.lon) ?: return
    val palette = LocalPalette.current
    val (back, fore) = when (heat.level.lowercase()) {
        "high" -> palette.pair(Color(0xFFFDE0DC), Color(0xFF5C2B27)) to palette.pair(Color(0xFFB42318), Color(0xFFFF9A8F))
        "moderate" -> palette.pair(Color(0xFFFCEBD2), Color(0xFF4A3315)) to palette.pair(Color(0xFF8A4B00), Color(0xFFFFC27A))
        else -> palette.pair(Color(0xFFE3F1EA), Color(0xFF1F3A2E)) to palette.pair(Color(0xFF1F6B4A), Color(0xFF8FD6B0))
    }
    Row(
        modifier = GlanceModifier.cornerRadius(12.dp).background(back).padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(provider = ImageProvider(R.drawable.ic_heat), contentDescription = null, colorFilter = ColorFilter.tint(fore), modifier = GlanceModifier.size(width = 10.dp, height = 13.dp))
        Spacer(GlanceModifier.width(5.dp))
        val wbgt = heat.wbgt?.takeIf { showWbgt }?.let { " · WBGT ${it.roundToInt()}" }.orEmpty()
        Text("Heat: ${heat.level}$wbgt", style = TextStyle(color = fore, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
    }
}
