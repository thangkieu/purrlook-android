package com.thangkieu.purrlook.core

import java.time.LocalDate

/** One all-day event in the phone's calendar, standing for one of your lunar events on one solar day. */
data class LunarCopy(val epochDay: Long, val title: String, val about: String)

/**
 * The solar days your lunar events fall on, to copy into the phone's calendar. A phone calendar can't repeat
 * on a lunar date, so each year (or month) gets its own copy.
 */
object LunarCopies {
    /** How many years after this one are filled in. */
    const val YEARS = 10

    /** From the start of last year, so copies don't vanish at New Year, to the end of the last year filled in. */
    fun range(today: LocalDate): LongRange =
        LocalDate.of(today.year - 1, 1, 1).toEpochDay()..LocalDate.of(today.year + YEARS, 12, 31).toEpochDay()

    /** Every copy the calendar should hold, in date order. Uses [Chay.falls], like the widget and the reminders. */
    fun of(source: LunarSource, events: List<LunarEvent>, today: LocalDate): List<LunarCopy> =
        if (events.isEmpty()) emptyList() else range(today).flatMap { day ->
            events.filter { Chay.falls(source, day, it) }.map { LunarCopy(day, it.name, about(source.lunarOf(day)!!)) }
        }

    /** "Mùng 10 tháng 5 nhuận âm lịch". */
    private fun about(l: LunarDate) = "${Lunar.dayName(l.day)} ${Lunar.monthName(l)} âm lịch"

    /** What to change so the calendar holds exactly [wanted]. [have] is what it holds now, by row id. */
    fun changes(have: List<Pair<Long, LunarCopy>>, wanted: List<LunarCopy>): Changes {
        // Two events can have the same name and day, so count them rather than compare sets.
        val missing = wanted.groupingBy { it }.eachCount().toMutableMap()
        val remove = have.filter { (_, copy) ->
            val left = missing[copy] ?: 0
            if (left > 0) missing[copy] = left - 1
            left == 0
        }.map { it.first }
        return Changes(remove, missing.flatMap { (copy, n) -> List(n) { copy } })
    }

    data class Changes(val remove: List<Long>, val add: List<LunarCopy>)
}
