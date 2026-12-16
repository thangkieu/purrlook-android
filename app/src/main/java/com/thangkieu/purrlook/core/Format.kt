package com.thangkieu.purrlook.core

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object Format {
    private val symbols = DecimalFormatSymbols(Locale.US)

    /** Whole numbers for currencies that have no cents in practice, like dong; two places otherwise. */
    fun price(value: Double, currency: String): String {
        val pattern = if (currency.uppercase() in setOf("VND", "IDR", "JPY", "KRW")) "#,##0" else "#,##0.00"
        return DecimalFormat(pattern, symbols).format(value)
    }

    /** "▲ 0.62%", "▼ 0.18%" or "0.00%", so up and down read apart without colour. */
    fun percent(p: Double?): String {
        if (p == null) return "–"
        val text = DecimalFormat("0.00", symbols).format(abs(p)) + "%"
        return when {
            p >= 0.005 -> "▲ $text"
            p <= -0.005 -> "▼ $text"
            else -> text
        }
    }

    fun direction(p: Double?): Int = when {
        p == null -> 0
        p >= 0.005 -> 1
        p <= -0.005 -> -1
        else -> 0
    }

    /** The ticker as people say it: FPT.VN is shown as FPT, VOO stays VOO. */
    fun shortSymbol(symbol: String): String = when {
        symbol.endsWith(".VN") || symbol.endsWith(".HN") -> symbol.substringBeforeLast('.')
        else -> symbol
    }

    /** A short market label for a ticker, from its suffix. */
    fun market(symbol: String): String = when {
        symbol.endsWith(".L") -> "LSE"
        symbol.endsWith(".SI") -> "SGX"
        symbol.endsWith(".VN") -> "HOSE"
        symbol.endsWith(".HN") -> "HNX"
        symbol.contains('.') -> symbol.substringAfterLast('.')
        else -> "US"
    }

    /** Where a ticker trades, in words, for the small card: "London", "Singapore", "Vietnam" or "US". */
    fun place(symbol: String): String = when {
        symbol.endsWith(".L") -> "London"
        symbol.endsWith(".SI") -> "Singapore"
        symbol.endsWith(".VN") || symbol.endsWith(".HN") -> "Vietnam"
        symbol.contains('.') -> symbol.substringAfterLast('.')
        else -> "US"
    }

    fun clock(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofPattern("h:mm a", locale).withZone(zone).format(Instant.ofEpochMilli(epochMillis))

    /** "Arr" when the bus is due within the minute, otherwise whole minutes from now. */
    fun minutesUntil(epochMillis: Long, now: Long): String {
        val minutes = ((epochMillis - now) / 60_000.0).toInt()
        return if (minutes <= 0) "Arr" else "$minutes min"
    }

    /**
     * Bus times for the widget: clock times, because a widget can't count down between updates,
     * except a bus due within the minute, which shows "Arr" like the app's Next buses.
     */
    fun busClock(times: List<Long>, now: Long, max: Int, zone: ZoneId = ZoneId.systemDefault()): String {
        val upcoming = times.filter { it > now - 60_000 }.take(max)
        if (upcoming.isEmpty()) return "–"
        val pattern = DateTimeFormatter.ofPattern("h:mm")
        return upcoming.joinToString(" · ") { t ->
            if (((t - now) / 60_000.0).toInt() <= 0) "Arr" else pattern.format(Instant.ofEpochMilli(t).atZone(zone))
        }
    }

    /** Arrivals still to come, as the widget shows them: "2 · 9 min" or "Arr · 7 min". */
    fun arrivalsShort(times: List<Long>, now: Long, max: Int = 2): String {
        val upcoming = times.filter { it > now - 60_000 }.take(max)
        if (upcoming.isEmpty()) return "–"
        val parts = upcoming.map { t ->
            val m = ((t - now) / 60_000.0).toInt()
            if (m <= 0) "Arr" else "$m"
        }
        return if (parts.last() == "Arr") parts.joinToString(" · ") else parts.joinToString(" · ") + " min"
    }
}
