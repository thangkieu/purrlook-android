package com.thangkieu.purrlook.core

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * The days of the lunar month to eat vegetarian. The sets are the ones Vietnamese temples and sites list
 * (phatgiao.org.vn, vanhoatamlinh.com and others agree on these four).
 */
@Serializable
enum class ChaySet(val label: String, val days: List<Int>) {
    Off("Không ăn chay", emptyList()),
    Nhi("Nhị trai", listOf(1, 15)),
    Tu("Tứ trai", listOf(1, 14, 15, 30)),
    Luc("Lục trai", listOf(8, 14, 15, 23, 29, 30)),
    Thap("Thập trai", listOf(1, 8, 14, 15, 18, 23, 24, 28, 29, 30)),
    Custom("Tự chọn", emptyList()),
}

/** A day of the lunar calendar you want to remember, such as a giỗ. */
@Serializable
enum class Repeat(val label: String) { Yearly("Hằng năm"), Monthly("Hằng tháng"), Once("Một lần") }

@Serializable
data class LunarEvent(
    val id: String,
    val name: String,
    /** 1 to 30. */
    val day: Int,
    /** 1 to 12. Not used by a monthly event. */
    val month: Int = 1,
    val repeat: Repeat = Repeat.Yearly,
    /** For a one-off event: the lunar year, such as 2027 for Đinh Mùi. */
    val year: Int = 0,
    /** In a year with a leap month of [month], also remind on the leap month. Off: the regular month only. */
    val leapToo: Boolean = false,
    val remindEve: Boolean = true,
    val remindDay: Boolean = true,
) {
    /** "12/3 âm · hằng năm", "15 âm · hằng tháng", "2/8/2027 âm". */
    val when_: String
        get() = when (repeat) {
            Repeat.Monthly -> "$day âm · hằng tháng"
            Repeat.Yearly -> "$day/$month âm · hằng năm"
            Repeat.Once -> "$day/$month/$year âm"
        }
}

object Chay {
    /** When the reminders go off: the evening before and the morning of the day. */
    val EVE: LocalTime = LocalTime.of(20, 0)
    val MORNING: LocalTime = LocalTime.of(8, 0)

    /** How far ahead reminders are looked for. A yearly event is always inside it. */
    const val AHEAD = 400

    /**
     * The vegetarian days of one lunar month that has [length] days (29 or 30). In a 29-day month the
     * days at the end of the month move one day earlier, so you keep as many days: thập trai ends
     * 27, 28, 29 and lục trai 28, 29, as most Vietnamese sources say.
     */
    fun days(set: ChaySet, custom: List<Int>, length: Int): Set<Int> {
        val base = (if (set == ChaySet.Custom) custom else set.days).filter { it in 1..30 }.toSortedSet()
        if (length >= 30 || 30 !in base) return base
        // The run of days that ends on the 30th moves back one.
        var start = 30
        while (start - 1 in base) start--
        return base.map { if (it >= start) it - 1 else it }.toSortedSet()
    }

    /** The length of the lunar month [l] falls in: 30 if the day 29 days after its first is still in it. */
    fun monthLength(source: LunarSource, epochDay: Long, l: LunarDate): Int {
        val first = epochDay - (l.day - 1)
        return if (source.lunarOf(first + 29)?.day == 30) 30 else 29
    }

    /** A vegetarian day on [epochDay], or false. */
    fun isChay(source: LunarSource, epochDay: Long, set: ChaySet, custom: List<Int>): Boolean {
        if (set == ChaySet.Off) return false
        val l = source.lunarOf(epochDay) ?: return false
        return l.day in days(set, custom, monthLength(source, epochDay, l))
    }

    /** True when [event] falls on [epochDay]. A day 30 in a 29-day month falls on the 29th. */
    fun falls(source: LunarSource, epochDay: Long, event: LunarEvent): Boolean {
        val l = source.lunarOf(epochDay) ?: return false
        val len = monthLength(source, epochDay, l)
        val day = event.day.coerceAtMost(len)
        if (l.day != day) return false
        return when (event.repeat) {
            Repeat.Monthly -> true
            Repeat.Yearly -> l.month == event.month && (!l.leap || event.leapToo)
            Repeat.Once -> l.month == event.month && l.year == event.year && !l.leap
        }
    }

    /** The next day, from [from] on, that [event] falls on, within [AHEAD] days. */
    fun next(source: LunarSource, from: Long, event: LunarEvent): Long? =
        (from until from + AHEAD).firstOrNull { falls(source, it, event) }

    /** The next vegetarian day from [from] on. */
    fun nextChay(source: LunarSource, from: Long, set: ChaySet, custom: List<Int>): Long? =
        if (set == ChaySet.Off) null else (from until from + 62).firstOrNull { isChay(source, it, set, custom) }

    /**
     * Every reminder due after [now], soonest first, up to [limit]. Each day you eat vegetarian or
     * an event falls on gives a reminder at 8 PM the evening before and 8 AM on the day, as turned on.
     */
    fun reminders(
        source: LunarSource,
        now: LocalDateTime,
        set: ChaySet,
        custom: List<Int>,
        chayEve: Boolean,
        chayDay: Boolean,
        events: List<LunarEvent>,
        limit: Int = 50,
    ): List<Reminder> {
        val out = mutableListOf<Reminder>()
        val today = now.toLocalDate().toEpochDay()
        val chayOn = set != ChaySet.Off && (chayEve || chayDay)
        val live = events.filter { it.remindEve || it.remindDay }
        if (!chayOn && live.isEmpty()) return out
        // From today, so a reminder for tomorrow's day still counts tonight.
        for (d in today until today + AHEAD + 1) {
            val l = source.lunarOf(d) ?: continue
            val date = LocalDate.ofEpochDay(d)
            if (chayOn && d - today < 62 && isChay(source, d, set, custom)) {
                if (chayEve) out += Reminder(date.minusDays(1).atTime(EVE), d, Reminder.Kind.ChayEve, null, l)
                if (chayDay) out += Reminder(date.atTime(MORNING), d, Reminder.Kind.ChayDay, null, l)
            }
            for (e in live) {
                if (!falls(source, d, e)) continue
                if (e.remindEve) out += Reminder(date.minusDays(1).atTime(EVE), d, Reminder.Kind.EventEve, e, l)
                if (e.remindDay) out += Reminder(date.atTime(MORNING), d, Reminder.Kind.EventDay, e, l)
            }
            if (out.count { it.at.isAfter(now) } >= limit) break
        }
        return out.filter { it.at.isAfter(now) }.sortedBy { it.at }.take(limit)
    }

    /** The title and text of a reminder's notification, in Vietnamese like the rest of Lịch âm. */
    fun words(r: Reminder, set: ChaySet): Pair<String, String> {
        val date = LocalDate.ofEpochDay(r.epochDay)
        val l = r.lunar
        val solar = "${Lunar.weekdayLong(date.dayOfWeek)} ${date.dayOfMonth}/${date.monthValue}"
        val lunar = "${l.day}/${l.month}${if (l.leap) " nhuận" else ""} âm"
        val dayName = Lunar.dayName(l.day)
        return when (r.kind) {
            Reminder.Kind.ChayEve -> "Mai ăn chay · $dayName" to "$solar · $lunar · ${set.label}"
            Reminder.Kind.ChayDay -> "Hôm nay ăn chay" to "$dayName ${Lunar.monthName(l)} · ${set.label}"
            Reminder.Kind.EventEve -> "Mai: ${r.event!!.name}" to "$solar · $lunar"
            Reminder.Kind.EventDay -> "Hôm nay: ${r.event!!.name}" to "$solar · $lunar"
        }
    }
}

/** One notification to show at [at], about the day [epochDay]. */
data class Reminder(val at: LocalDateTime, val epochDay: Long, val kind: Kind, val event: LunarEvent?, val lunar: LunarDate) {
    enum class Kind { ChayEve, ChayDay, EventEve, EventDay }

    /** The same for the same day and reason, so a reminder shown twice replaces itself. */
    val notificationId: Int get() = (epochDay * 31 + kind.ordinal * 7 + (event?.id?.hashCode() ?: 0)).toInt()
}
