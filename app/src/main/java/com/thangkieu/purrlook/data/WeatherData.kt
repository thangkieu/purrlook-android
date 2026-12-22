package com.thangkieu.purrlook.data

import android.content.Context
import com.thangkieu.purrlook.core.Nea
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Fetches NEA's forecasts and readings for the weather widget. No key needed. */
object WeatherData {
    suspend fun refresh(context: Context) = coroutineScope {
        val two = async { runCatching { Nea.parseTwoHour(Http.get(Nea.TWO_HOUR_URL)) }.getOrNull() }
        val day = async { runCatching { Nea.parseDay(Http.get(Nea.DAY_URL)) }.getOrNull() }
        val four = async { runCatching { Nea.parseFourDay(Http.get(Nea.FOUR_DAY_URL)) }.getOrNull() }
        val heat = async { runCatching { Nea.parseHeat(Http.get(Nea.HEAT_URL)) }.getOrNull() }
        val temps = async { runCatching { Nea.parseTemps(Http.get(Nea.TEMP_URL)) }.getOrNull() }
        val t = two.await(); val d = day.await(); val f = four.await(); val h = heat.await(); val a = temps.await()
        val got = listOf(t?.forecasts?.isNotEmpty(), d?.periods?.isNotEmpty() ?: d?.high?.let { true }, f?.isNotEmpty(), h?.isNotEmpty(), a?.isNotEmpty())
        Store.update(context) { st ->
            val w = st.weather
            st.copy(
                weather = w.copy(
                    areas = t?.areas?.takeIf { it.isNotEmpty() } ?: w.areas,
                    nowcast = t?.forecasts?.takeIf { it.isNotEmpty() } ?: w.nowcast,
                    nowcastEnd = t?.end?.takeIf { it > 0 } ?: w.nowcastEnd,
                    low = d?.low ?: w.low,
                    high = d?.high ?: w.high,
                    dayText = d?.text?.takeIf { it.isNotBlank() } ?: w.dayText,
                    periods = d?.periods?.takeIf { it.isNotEmpty() } ?: w.periods,
                    days = f?.takeIf { it.isNotEmpty() } ?: w.days,
                    heat = h?.takeIf { it.isNotEmpty() } ?: w.heat,
                    temps = a?.takeIf { it.isNotEmpty() } ?: w.temps,
                    updatedAt = if (got.any { it == true }) System.currentTimeMillis() else w.updatedAt,
                ),
                weatherError = when {
                    got.none { it == true } -> "Couldn't reach NEA. Check your connection."
                    got.any { it != true } -> "Some of NEA's weather didn't update"
                    else -> null
                },
            )
        }
    }
}
