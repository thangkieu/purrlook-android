package com.thangkieu.purrlook.core

import java.time.LocalDate

/**
 * A holiday that the pet's room is decorated for, from [before] days ahead of it until [after] days past it. The day
 * itself is the one its treat, [holiday], comes on.
 */
enum class Festival(val holiday: Gift, val before: Int = 7, val after: Int = 2) {
    /** 18 December to New Year's Day. */
    Christmas(Gift.Christmas, after = 7);

    companion object {
        /** The festival the room is decorated for on [date], or null. */
        fun on(date: LocalDate): Festival? =
            entries.firstOrNull { f -> (-f.after..f.before).any { Gifts.startsOn(date.plusDays(it.toLong())) == f.holiday } }
    }
}
