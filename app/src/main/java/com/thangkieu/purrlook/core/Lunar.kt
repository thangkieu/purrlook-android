package com.thangkieu.purrlook.core

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * A date in the lunar calendar. [year] uses the Gregorian number of the year it mostly overlaps
 * (lunar 2026 = Bính Ngọ). [month] is 1 to 12; a leap month repeats the number of the month before it.
 */
data class LunarDate(val year: Int, val month: Int, val day: Int, val leap: Boolean)

/** Turns a solar day, counted as days since 1970-01-01, into its lunar date, or null when it can't. */
fun interface LunarSource {
    fun lunarOf(epochDay: Long): LunarDate?
}

/**
 * The lunar calendar from a table, for when ICU's ChineseCalendar isn't there. It covers
 * 11 January 2024 to early 2037 and was checked against ICU for every day of 2024 to 2036.
 *
 * Like ICU's ChineseCalendar, the months follow the Chinese calendar, worked out for UTC+8
 * (China and Singapore). Vietnam's calendar uses UTC+7, and very rarely starts a month a day apart.
 */
object LunarTable : LunarSource {
    /** 2024-01-11, day 1 of lunar month 12 of lunar year 2023. */
    const val FIRST = 19733L

    /** One character per lunar month from [FIRST] on: 1 is a 30-day month, 0 a 29-day month. */
    private const val LENS =
        "101001011011010100101011101010010011110101001001101110100100110110101010010110110101010011010110101010010110110101001010111010100101011011010010011011101001001011"

    /** Positions in [LENS] that are leap months. */
    private val LEAP = setOf(19, 55, 90, 123, 155)

    private class Month(val start: Long, val len: Int, val month: Int, val leap: Boolean, val year: Int)

    private val months: List<Month> = buildList {
        var start = FIRST
        var m = 12
        var year = 2023
        LENS.forEachIndexed { i, c ->
            val leap = i in LEAP
            if (i > 0 && !leap) {
                m = m % 12 + 1
                if (m == 1) year++
            }
            val len = if (c == '1') 30 else 29
            add(Month(start, len, m, leap, year))
            start += len
        }
    }

    /** The first day after the table. */
    val end: Long get() = months.last().let { it.start + it.len }

    override fun lunarOf(epochDay: Long): LunarDate? {
        if (epochDay < FIRST || epochDay >= end) return null
        var lo = 0
        var hi = months.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (months[mid].start <= epochDay) lo = mid else hi = mid - 1
        }
        val m = months[lo]
        return LunarDate(m.year, m.month, (epochDay - m.start + 1).toInt(), m.leap)
    }
}

/**
 * A day to keep: Mùng 1 and Rằm of each month (minor), the Buddhist commemorations (major), and the
 * lunar events you added in the app ([own]), which look like the minor ones.
 */
data class LunarMark(val epochDay: Long, val name: String, val major: Boolean, val lunar: LunarDate, val own: Boolean = false)

/** Vietnamese names and the days to keep. */
object Lunar {
    private val CAN = listOf("Giáp", "Ất", "Bính", "Đinh", "Mậu", "Kỷ", "Canh", "Tân", "Nhâm", "Quý")
    private val CHI = listOf("Tý", "Sửu", "Dần", "Mão", "Thìn", "Tỵ", "Ngọ", "Mùi", "Thân", "Dậu", "Tuất", "Hợi")

    /** How far ahead the list of days to keep looks. */
    const val SPAN = 30

    /**
     * Buddhist commemorations (Mahayana, as kept in Singapore and Vietnamese temples), by lunar month
     * and day. Only in months that aren't leap months. A day-30 one falls on day 29 in a 29-day month.
     */
    val FEASTS: Map<Pair<Int, Int>, String> = mapOf(
        (1 to 1) to "Vía Phật Di Lặc",
        (2 to 8) to "Phật xuất gia",
        (2 to 15) to "Phật nhập Niết bàn",
        (2 to 19) to "Vía Quán Âm",
        (2 to 21) to "Vía Phổ Hiền",
        (4 to 4) to "Vía Văn Thù",
        (4 to 8) to "Phật đản (8/4)",
        (4 to 15) to "Đại lễ Phật đản",
        (6 to 19) to "Quán Âm thành đạo",
        (7 to 13) to "Vía Đại Thế Chí",
        (7 to 15) to "Lễ Vu Lan",
        (7 to 30) to "Vía Địa Tạng",
        (9 to 19) to "Quán Âm xuất gia",
        (9 to 30) to "Vía Dược Sư",
        (11 to 17) to "Vía Phật A Di Đà",
        (12 to 8) to "Phật thành đạo",
    )

    fun dayName(d: Int): String = when {
        d <= 10 -> "Mùng $d"
        d == 15 -> "Rằm"
        else -> "Ngày $d"
    }

    /** "tháng 11", "tháng Giêng", "tháng Chạp", "tháng 4 nhuận". */
    fun monthName(month: Int, leap: Boolean): String {
        val name = when (month) {
            1 -> "Giêng"
            12 -> "Chạp"
            else -> month.toString()
        }
        return "tháng $name" + if (leap) " nhuận" else ""
    }

    fun monthName(l: LunarDate): String = monthName(l.month, l.leap)

    /** Can Chi, such as "Bính Ngọ" for lunar 2026. */
    fun yearName(year: Int): String = CAN[Math.floorMod(year + 6, 10)] + " " + CHI[Math.floorMod(year + 8, 12)]

    /** "CN", "T2" … "T7". */
    fun weekdayShort(d: DayOfWeek): String = if (d == DayOfWeek.SUNDAY) "CN" else "T${d.value + 1}"

    fun weekdayLong(d: DayOfWeek): String = when (d) {
        DayOfWeek.SUNDAY -> "Chủ nhật"
        DayOfWeek.MONDAY -> "Thứ hai"
        DayOfWeek.TUESDAY -> "Thứ ba"
        DayOfWeek.WEDNESDAY -> "Thứ tư"
        DayOfWeek.THURSDAY -> "Thứ năm"
        DayOfWeek.FRIDAY -> "Thứ sáu"
        DayOfWeek.SATURDAY -> "Thứ bảy"
    }

    /** "17/11 âm lịch", or "17/4 nhuận âm lịch" in a leap month. */
    fun lunarShort(l: LunarDate): String = "${l.day}/${l.month}" + (if (l.leap) " nhuận" else "") + " âm lịch"

    fun dayMonth(date: LocalDate): String = "${date.dayOfMonth}/${date.monthValue}"
    fun dayMonthYear(date: LocalDate): String = "${date.dayOfMonth}/${date.monthValue}/${date.year}"

    /** "Hôm nay", "Ngày mai", "còn 9 ngày", or "3 ngày trước" for a day already past. */
    fun countdown(days: Long): String = when {
        days == 0L -> "Hôm nay"
        days == 1L -> "Ngày mai"
        days > 1 -> "còn $days ngày"
        else -> "${-days} ngày trước"
    }

    /** The mark on one day, if any. A commemoration takes the place of Mùng 1 or Rằm on the same day. */
    fun markOn(source: LunarSource, epochDay: Long): LunarMark? {
        val l = source.lunarOf(epochDay) ?: return null
        if (!l.leap) {
            FEASTS[l.month to l.day]?.let { return LunarMark(epochDay, it, true, l) }
            if (l.day == 29 && source.lunarOf(epochDay + 1)?.day == 1) {
                FEASTS[l.month to 30]?.let { return LunarMark(epochDay, it, true, l) }
            }
        }
        if (l.day == 1 || l.day == 15) return LunarMark(epochDay, dayName(l.day) + " " + monthName(l), false, l)
        return null
    }

    /** Everything on one day: a commemoration, then your own [events] in their order, then Mùng 1 or Rằm. */
    fun marksOn(source: LunarSource, epochDay: Long, events: List<LunarEvent>): List<LunarMark> {
        val l = source.lunarOf(epochDay) ?: return emptyList()
        val mark = markOn(source, epochDay)
        val own = events.filter { Chay.falls(source, epochDay, it) }.map { LunarMark(epochDay, it.name, false, l, own = true) }
        return listOfNotNull(mark?.takeIf { it.major }) + own + listOfNotNull(mark?.takeIf { !it.major })
    }

    /** The marks of one day as one, with their names joined: "Lễ Vu Lan · Giỗ ông nội". */
    fun joined(marks: List<LunarMark>): LunarMark? =
        marks.firstOrNull()?.copy(name = marks.joinToString(" · ") { it.name })

    /** Every mark from [today] through [today] + [span] days, your own [events] included, in date order. */
    fun upcoming(source: LunarSource, today: Long, span: Int = SPAN, events: List<LunarEvent> = emptyList()): List<LunarMark> =
        (today..today + span).flatMap { marksOn(source, it, events) }

    /** The first commemoration or event of your own in [list], or else its first mark. */
    fun headline(list: List<LunarMark>): LunarMark? = list.firstOrNull { it.major || it.own } ?: list.firstOrNull()

    /** "Sắp tới: Vía Phật A Di Đà · 25/12", or "Hôm nay: …" when it is today. */
    fun soon(mark: LunarMark?, today: Long): String? = mark?.let {
        if (it.epochDay == today) "Hôm nay: ${it.name}"
        else "Sắp tới: ${it.name} · ${dayMonth(LocalDate.ofEpochDay(it.epochDay))}"
    }

    /** For a day you picked: its mark, if any, then how far it is from today. "Rằm tháng 11 · còn 9 ngày". */
    fun focusLine(mark: LunarMark?, day: Long, today: Long): String =
        (mark?.let { it.name + " · " } ?: "") + countdown(day - today)

    /** Monday to Sunday of the week that holds [day]. */
    fun week(day: LocalDate): List<LocalDate> {
        val monday = day.minusDays((day.dayOfWeek.value - 1).toLong())
        return (0L until 7L).map { monday.plusDays(it) }
    }

    /** The weeks of a solar month, Monday first; days of other months are null. */
    fun monthGrid(year: Int, month: Int): List<List<LocalDate?>> {
        val first = LocalDate.of(year, month, 1)
        val lead = first.dayOfWeek.value - 1
        val cells = List(lead) { null } + (1..first.lengthOfMonth()).map { first.withDayOfMonth(it) }
        val padded = cells + List((7 - cells.size % 7) % 7) { null }
        return padded.chunked(7)
    }

    /** Whether [text] fits on one line [widthDp] wide at [sp], taking each character as about 0.58 of the size. */
    fun fits(text: String, widthDp: Float, sp: Float, factor: Float = 0.58f): Boolean = text.length * sp * factor <= widthDp

    /** The first of [choices] that fits, or the last. */
    fun firstFitting(choices: List<String>, widthDp: Float, sp: Float): String =
        choices.firstOrNull { fits(it, widthDp, sp) } ?: choices.last()
}
