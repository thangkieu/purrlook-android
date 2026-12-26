package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.LunarCopies
import com.thangkieu.purrlook.core.LunarCopy
import com.thangkieu.purrlook.core.LunarEvent
import com.thangkieu.purrlook.core.Repeat
import com.thangkieu.purrlook.core.VietLunar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The copies of your lunar events that go into the phone's calendar. */
class LunarCopiesTest {
    private val today = LocalDate.of(2026, 12, 26)
    private fun of(vararg events: LunarEvent, on: LocalDate = today) = LunarCopies.of(VietLunar, events.toList(), on)
    private fun LunarCopy.date() = LocalDate.ofEpochDay(epochDay)

    @Test fun aYearlyEventGetsOneCopyAYearOnItsSolarDay() {
        val copies = of(LunarEvent("g", "Giỗ ông nội", day = 12, month = 3))
        assertEquals((2025..2036).toList(), copies.map { it.date().year })
        assertEquals(LunarCopy(LocalDate.of(2027, 4, 18).toEpochDay(), "Giỗ ông nội", "Ngày 12 tháng 3 âm lịch"), copies.single { it.date().year == 2027 })
    }

    @Test fun aLeapMonthCountsOnlyWhenAskedFor() {
        // 2028 has a leap 5th month.
        val event = LunarEvent("e", "Kỷ niệm", day = 10, month = 5)
        fun in2028(e: LunarEvent) = of(e).filter { it.date().year == 2028 }.map { it.about }
        assertEquals(listOf("Mùng 10 tháng 5 âm lịch"), in2028(event))
        assertEquals(listOf("Mùng 10 tháng 5 âm lịch", "Mùng 10 tháng 5 nhuận âm lịch"), in2028(event.copy(leapToo = true)))
    }

    @Test fun monthlyAndOneOffEvents() {
        val monthly = of(LunarEvent("r", "Cúng rằm", day = 15, repeat = Repeat.Monthly))
        // Twelve years of lunar months, about 12.4 a year.
        assertTrue("${monthly.size}", monthly.size in 147..150)
        assertTrue(monthly.all { VietLunar.lunarOf(it.epochDay)!!.day == 15 })
        val once = LunarEvent("o", "Đi chùa", day = 12, month = 3, repeat = Repeat.Once, year = 2028)
        assertEquals(listOf(2028), of(once).map { it.date().year })
        assertEquals(emptyList<LunarCopy>(), of(once.copy(year = 2050)))
    }

    @Test fun aNewYearAddsAYearAndDropsTheOldest() {
        val event = LunarEvent("g", "Giỗ", day = 12, month = 3)
        val before = of(event)
        val changes = LunarCopies.changes(before.mapIndexed { i, c -> i.toLong() to c }, of(event, on = LocalDate.of(2027, 1, 1)))
        assertEquals(listOf(2025), changes.remove.map { before[it.toInt()].date().year })
        assertEquals(listOf(2037), changes.add.map { it.date().year })
    }

    @Test fun onlyWhatChangedIsWritten() {
        val a = LunarCopy(1, "A", "")
        val b = LunarCopy(2, "B", "")
        val have = listOf(10L to a, 11L to b)
        assertEquals(LunarCopies.Changes(emptyList(), emptyList()), LunarCopies.changes(have, listOf(b, a)))
        assertEquals(LunarCopies.Changes(listOf(11), listOf(b.copy(title = "C"))), LunarCopies.changes(have, listOf(a, b.copy(title = "C"))))
        assertEquals(LunarCopies.Changes(listOf(10, 11), emptyList()), LunarCopies.changes(have, emptyList()))
        // Two events with the same name on the same day stay two, and a stray extra goes.
        assertEquals(LunarCopies.Changes(listOf(11), listOf(a)), LunarCopies.changes(have, listOf(a, a)))
        assertEquals(LunarCopies.Changes(listOf(12), emptyList()), LunarCopies.changes(listOf(10L to a, 12L to a), listOf(a)))
    }
}
