package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.Lunar
import com.thangkieu.purrlook.core.LunarEvent
import com.thangkieu.purrlook.core.Repeat
import com.thangkieu.purrlook.core.VietLunar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The lunar events you add in the app, as the Lịch âm widget marks and lists them. */
class OwnLunarEventsTest {
    private val src = VietLunar
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
    private fun names(epochDay: Long, vararg events: LunarEvent) = Lunar.marksOn(src, epochDay, events.toList()).map { it.name }

    /** The solar days of [year] that [event] is marked on. */
    private fun daysIn(year: Int, event: LunarEvent) = (day(year, 1, 1)..day(year, 12, 31)).filter { d ->
        Lunar.marksOn(src, d, listOf(event)).any { it.own }
    }

    @Test fun aYearlyEventIsMarkedOnItsSolarDayEveryYear() {
        val gio = LunarEvent("g", "Giỗ ông nội", day = 12, month = 3)
        assertEquals(listOf(day(2027, 4, 18)), daysIn(2027, gio))
        for (year in 2025..2036) {
            val days = daysIn(year, gio)
            assertEquals("$year", 1, days.size)
            val l = src.lunarOf(days.single())!!
            assertEquals("$year", listOf(12, 3, false), listOf(l.day, l.month, l.leap))
        }
    }

    @Test fun inALeapYearOnlyTheRegularMonthUnlessAskedForBoth() {
        // 2028 has a leap 5th month.
        val event = LunarEvent("e", "Kỷ niệm", day = 10, month = 5)
        assertFalse(src.lunarOf(daysIn(2028, event).single())!!.leap)
        assertEquals(listOf(false, true), daysIn(2028, event.copy(leapToo = true)).map { src.lunarOf(it)!!.leap })
    }

    @Test fun day30FallsOnThe29thOfAShortMonth() {
        // Tháng Chạp before Tết Đinh Mùi has 29 days and ends on 5/2/2027.
        assertEquals(listOf("Giỗ bà"), names(day(2027, 2, 5), LunarEvent("g", "Giỗ bà", day = 30, month = 12)))
    }

    @Test fun anEventSharesItsDayWithWhatIsAlreadyThere() {
        val monthly = LunarEvent("r", "Cúng rằm", day = 15, repeat = Repeat.Monthly)
        // Rằm tháng 11: yours comes first.
        assertEquals(listOf("Cúng rằm", "Rằm tháng 11"), names(day(2026, 12, 23), monthly))
        // 17/11 is a commemoration, which comes before yours; two of yours keep their order.
        val a = LunarEvent("a", "Kỷ niệm", day = 17, month = 11)
        val b = LunarEvent("b", "Giỗ", day = 17, month = 11)
        val marks = Lunar.marksOn(src, day(2026, 12, 25), listOf(a, b))
        assertEquals(listOf("Vía Phật A Di Đà", "Kỷ niệm", "Giỗ"), marks.map { it.name })
        assertEquals(listOf(true, false, false), marks.map { it.major })
        assertEquals("Vía Phật A Di Đà · Kỷ niệm · Giỗ", Lunar.joined(marks)!!.name)
        assertNull(Lunar.joined(emptyList()))
    }

    @Test fun theListAndTheComingLineIncludeYourEvents() {
        val today = day(2026, 12, 26)
        val event = LunarEvent("e", "Kỷ niệm", day = 25, month = 11)
        val list = Lunar.upcoming(src, today, events = listOf(event))
        assertEquals("Kỷ niệm" to day(2027, 1, 2), list.first().let { it.name to it.epochDay })
        assertEquals(list.sortedBy { it.epochDay }, list)
        assertEquals("Sắp tới: Kỷ niệm · 2/1", Lunar.soon(Lunar.headline(list), today))
        // Without events of your own, nothing changes.
        assertEquals(Lunar.upcoming(src, today), list.filter { !it.own })
        assertTrue(Lunar.upcoming(src, today).none { it.own })
    }
}
