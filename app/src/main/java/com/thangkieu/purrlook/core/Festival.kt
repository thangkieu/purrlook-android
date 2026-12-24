package com.thangkieu.purrlook.core

import java.time.LocalDate
import kotlin.math.abs

/**
 * A holiday that the pet's room is decorated for, from [before] days ahead of it until [after] days past it. The day
 * itself is the one its treat, [holiday], comes on.
 */
enum class Festival(val holiday: Gift, val before: Int = 7, val after: Int = 2) {
    /** Until New Year's Day. */
    Christmas(Gift.Christmas, after = 7),
    /** Until the fifteenth day. */
    NewYear(Gift.NewYear, after = 14),
    Raya(Gift.Raya),
    National(Gift.National),
    MidAutumn(Gift.MidAutumn),
    Deepavali(Gift.Deepavali);

    companion object {
        private val nearestFirst = (-entries.maxOf { it.after }..entries.maxOf { it.before }).sortedBy { abs(it) }

        /** The festival the room is decorated for on [date], or null. Where two overlap, the nearer one. */
        fun on(date: LocalDate): Festival? = nearestFirst.firstNotNullOfOrNull { days ->
            val treat = Gifts.startsOn(date.plusDays(days.toLong()))
            entries.firstOrNull { it.holiday == treat && days in -it.after..it.before }
        }
    }
}
