package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.Chay
import com.thangkieu.purrlook.core.ChaySet
import com.thangkieu.purrlook.core.LunarEvent
import com.thangkieu.purrlook.core.VietLunar
import com.thangkieu.purrlook.core.Reminder
import com.thangkieu.purrlook.core.Repeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Vegetarian days, lunar events and their reminders, on the Vietnamese calendar (22/12/2026 is 14/11 Bính Ngọ). */
class ChayTest {
    private val src = VietLunar
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()

    @Test fun setsKeepTheirDaysInA30DayMonth() {
        assertEquals(setOf(1, 15), Chay.days(ChaySet.Nhi, emptyList(), 30))
        assertEquals(setOf(1, 14, 15, 30), Chay.days(ChaySet.Tu, emptyList(), 30))
        assertEquals(setOf(8, 14, 15, 23, 29, 30), Chay.days(ChaySet.Luc, emptyList(), 30))
        assertEquals(setOf(1, 8, 14, 15, 18, 23, 24, 28, 29, 30), Chay.days(ChaySet.Thap, emptyList(), 30))
        assertEquals(emptySet<Int>(), Chay.days(ChaySet.Off, emptyList(), 30))
    }

    @Test fun inA29DayMonthTheLastDaysMoveOneDayEarlier() {
        assertEquals(setOf(1, 15), Chay.days(ChaySet.Nhi, emptyList(), 29))
        assertEquals(setOf(1, 14, 15, 29), Chay.days(ChaySet.Tu, emptyList(), 29))
        assertEquals(setOf(8, 14, 15, 23, 28, 29), Chay.days(ChaySet.Luc, emptyList(), 29))
        assertEquals(setOf(1, 8, 14, 15, 18, 23, 24, 27, 28, 29), Chay.days(ChaySet.Thap, emptyList(), 29))
        assertEquals(setOf(5, 29), Chay.days(ChaySet.Custom, listOf(5, 30), 29))
        assertEquals(setOf(5, 28, 29), Chay.days(ChaySet.Custom, listOf(5, 29, 30), 29))
        assertEquals(setOf(5, 29), Chay.days(ChaySet.Custom, listOf(5, 29), 29))
    }

    @Test fun thapTraiThisMonthAndInTheShortTháng12() {
        assertTrue(Chay.isChay(src, day(2026, 12, 22), ChaySet.Thap, emptyList()))  // 14/11
        assertTrue(Chay.isChay(src, day(2026, 12, 23), ChaySet.Thap, emptyList()))  // Rằm
        assertFalse(Chay.isChay(src, day(2026, 12, 24), ChaySet.Thap, emptyList())) // 16/11
        assertTrue(Chay.isChay(src, day(2027, 1, 7), ChaySet.Thap, emptyList()))    // 30/11, a 30-day month
        // Tháng Chạp has 29 days (8/1 to 5/2/2027): 27, 28, 29 in place of 28, 29, 30.
        assertEquals(29, Chay.monthLength(src, day(2027, 1, 8), src.lunarOf(day(2027, 1, 8))!!))
        assertTrue(Chay.isChay(src, day(2027, 2, 3), ChaySet.Thap, emptyList()))    // 27/12
        assertTrue(Chay.isChay(src, day(2027, 2, 5), ChaySet.Thap, emptyList()))    // 29/12
        assertFalse(Chay.isChay(src, day(2027, 2, 2), ChaySet.Thap, emptyList()))   // 26/12
        assertEquals(day(2026, 12, 26), Chay.nextChay(src, day(2026, 12, 24), ChaySet.Thap, emptyList()))
    }

    @Test fun yearlyMonthlyAndOnceEvents() {
        val gio = LunarEvent("g", "Giỗ ông nội", day = 12, month = 3)
        assertEquals(day(2027, 4, 18), Chay.next(src, day(2026, 12, 22), gio))
        val ram = LunarEvent("r", "Cúng rằm", day = 15, repeat = Repeat.Monthly)
        assertEquals(day(2026, 12, 23), Chay.next(src, day(2026, 12, 22), ram))
        val once = LunarEvent("o", "Đi chùa", day = 12, month = 3, repeat = Repeat.Once, year = 2028)
        assertEquals(null, Chay.next(src, day(2026, 12, 22), once)) // more than 400 days away
        val past = once.copy(year = 2026)
        assertEquals(null, Chay.next(src, day(2026, 12, 22), past))
        // A 30th in a 29-day month falls on the 29th: 29/12 Bính Ngọ is 5/2/2027.
        val last = LunarEvent("l", "Tất niên", day = 30, month = 12)
        assertEquals(day(2027, 2, 5), Chay.next(src, day(2026, 12, 22), last))
    }

    @Test fun aLeapMonthCountsOnlyWhenAsked() {
        // 2028 has a leap 5th month.
        val ev = LunarEvent("e", "Sinh nhật", day = 10, month = 5)
        val year = (day(2028, 1, 1) until day(2029, 1, 1))
        assertEquals(1, year.count { Chay.falls(src, it, ev) })
        assertEquals(2, year.count { Chay.falls(src, it, ev.copy(leapToo = true)) })
        assertTrue(year.any { src.lunarOf(it)!!.let { l -> l.leap && l.month == 5 } })
    }

    @Test fun remindersAt8PmTheEveningBeforeAnd8AmOnTheDay() {
        val now = LocalDateTime.of(2026, 12, 22, 21, 0)
        val r = Chay.reminders(src, now, ChaySet.Thap, emptyList(), chayEve = true, chayDay = true, events = emptyList())
        assertEquals(LocalDateTime.of(2026, 12, 23, 8, 0), r[0].at)
        assertEquals(Reminder.Kind.ChayDay, r[0].kind)
        assertEquals(LocalDateTime.of(2026, 12, 25, 20, 0), r[1].at)
        assertEquals(Reminder.Kind.ChayEve, r[1].kind)
        assertEquals(day(2026, 12, 26), r[1].epochDay)

        val early = Chay.reminders(src, LocalDateTime.of(2026, 12, 22, 7, 0), ChaySet.Thap, emptyList(), true, true, emptyList())
        val (title, text) = Chay.words(early.first { it.kind == Reminder.Kind.ChayEve }, ChaySet.Thap)
        assertEquals("Mai ăn chay · Rằm", title)
        assertEquals("Thứ tư 23/12 · 15/11 âm · Thập trai", text)

        val gio = LunarEvent("g", "Giỗ ông nội", day = 12, month = 3, remindDay = false)
        val ev = Chay.reminders(src, now, ChaySet.Off, emptyList(), true, true, listOf(gio))
        assertEquals(1, ev.size)
        assertEquals(LocalDateTime.of(2027, 4, 17, 20, 0), ev[0].at)
        assertEquals("Mai: Giỗ ông nội" to "Chủ nhật 18/4 · 12/3 âm", Chay.words(ev[0], ChaySet.Off))

        assertTrue(Chay.reminders(src, now, ChaySet.Thap, emptyList(), false, false, emptyList()).isEmpty())
    }
}
