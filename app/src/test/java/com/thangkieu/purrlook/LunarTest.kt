package com.thangkieu.purrlook

import com.ibm.icu.util.Calendar
import com.ibm.icu.util.ChineseCalendar
import com.ibm.icu.util.TimeZone
import com.thangkieu.purrlook.core.Lunar
import com.thangkieu.purrlook.core.LunarDate
import com.thangkieu.purrlook.core.LunarSource
import com.thangkieu.purrlook.core.LunarTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** The checks from the lunar widget's brief, on Monday 14/12/2026, plus the table against ICU. */
class LunarTest {
    /** ICU's Chinese calendar on the JVM (ICU4J), the same calculation as android.icu on the phone. */
    private val icu = LunarSource { day ->
        val cal = ChineseCalendar(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = day * 86_400_000L
        LunarDate(
            year = cal.get(Calendar.EXTENDED_YEAR) - 2637,
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
            leap = cal.get(Calendar.IS_LEAP_MONTH) == 1,
        )
    }

    private val today = LocalDate.of(2026, 12, 14).toEpochDay()
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()

    @Test fun todayIsMung6OfMonth11InTheYearBinhNgo() {
        for (source in listOf(icu, LunarTable)) {
            val l = source.lunarOf(today)!!
            assertEquals(LunarDate(2026, 11, 6, false), l)
            assertEquals("Mùng 6", Lunar.dayName(l.day))
            assertEquals("tháng 11", Lunar.monthName(l))
            assertEquals("Bính Ngọ", Lunar.yearName(l.year))
            // Month 11 starts on 9/12/2026.
            assertEquals(LunarDate(2026, 11, 1, false), source.lunarOf(day(2026, 12, 9)))
        }
    }

    @Test fun nextThirtyDaysHoldThreeDaysToKeep() {
        for (source in listOf(icu, LunarTable)) {
            val list = Lunar.upcoming(source, today)
            assertEquals(listOf("Rằm tháng 11", "Vía Phật A Di Đà", "Mùng 1 tháng Chạp"), list.map { it.name })
            assertEquals(listOf(day(2026, 12, 23), day(2026, 12, 25), day(2027, 1, 8)), list.map { it.epochDay })
            assertEquals(listOf(false, true, false), list.map { it.major })
            assertEquals(listOf("còn 9 ngày", "còn 11 ngày", "còn 25 ngày"), list.map { Lunar.countdown(it.epochDay - today) })
            assertEquals(
                listOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY, DayOfWeek.FRIDAY),
                list.map { LocalDate.ofEpochDay(it.epochDay).dayOfWeek },
            )
            assertEquals("Sắp tới: Vía Phật A Di Đà · 25/12", Lunar.soon(Lunar.headline(list), today))
        }
    }

    @Test fun decemberGridStartsOnTuesdayWithItsDots() {
        val grid = Lunar.monthGrid(2026, 12)
        assertNull(grid[0][0])
        assertEquals(LocalDate.of(2026, 12, 1), grid[0][1])
        assertEquals(DayOfWeek.TUESDAY, grid[0][1]!!.dayOfWeek)
        val marks = (1..31).mapNotNull { d -> Lunar.markOn(LunarTable, day(2026, 12, d))?.let { d to it.major } }
        assertEquals(listOf(9 to false, 23 to false, 25 to true), marks)
    }

    @Test fun tapping31DecemberShowsNgay23AndSeventeenDays() {
        val d = day(2026, 12, 31)
        val l = LunarTable.lunarOf(d)!!
        val date = LocalDate.ofEpochDay(d)
        assertEquals("Thứ năm, 31/12/2026", Lunar.weekdayLong(date.dayOfWeek) + ", " + Lunar.dayMonthYear(date))
        assertEquals("Ngày 23", Lunar.dayName(l.day))
        assertEquals("tháng 11", Lunar.monthName(l))
        assertEquals("còn 17 ngày", Lunar.focusLine(Lunar.markOn(LunarTable, d), d, today))
    }

    @Test fun namesFollowTheBrief() {
        assertEquals("Rằm", Lunar.dayName(15))
        assertEquals("Mùng 10", Lunar.dayName(10))
        assertEquals("Ngày 16", Lunar.dayName(16))
        assertEquals("tháng Giêng", Lunar.monthName(1, false))
        assertEquals("tháng Chạp", Lunar.monthName(12, false))
        assertEquals("tháng 4 nhuận", Lunar.monthName(4, true))
        assertEquals("Hôm nay", Lunar.countdown(0))
        assertEquals("Ngày mai", Lunar.countdown(1))
        assertEquals("3 ngày trước", Lunar.countdown(-3))
        assertEquals("T2", Lunar.weekdayShort(DayOfWeek.MONDAY))
        assertEquals("CN", Lunar.weekdayShort(DayOfWeek.SUNDAY))
    }

    @Test fun aFeastOnDay30FallsOnDay29InAShortMonthAndNeverInALeapMonth() {
        // Every day-30 feast in the table's years lands on day 29 or 30 of month 7 or 9, never in a leap month.
        var seen = 0
        var d = LunarTable.FIRST
        while (d < LunarTable.end - 1) {
            val m = Lunar.markOn(LunarTable, d)
            if (m != null && m.major) {
                assertTrue(!m.lunar.leap)
                if (m.name == "Vía Địa Tạng" || m.name == "Vía Dược Sư") {
                    seen++
                    val len = if (LunarTable.lunarOf(d + 1)!!.day == 1) m.lunar.day else 30
                    assertEquals(len, m.lunar.day)
                }
            }
            d++
        }
        assertTrue(seen >= 20)
    }

    @Test fun tableMatchesIcuForEveryDayOf2024To2036() {
        var leapDays = 0
        val months = mutableSetOf<Pair<Int, Int>>()
        for (d in LunarTable.FIRST..day(2036, 12, 31)) {
            val t = LunarTable.lunarOf(d)
            assertEquals("day ${LocalDate.ofEpochDay(d)}", icu.lunarOf(d), t)
            if (t!!.leap) {
                leapDays++
                months += t.year to t.month
            }
        }
        // The table has five leap months: 6 of 2025, 5 of 2028, 3 of 2031, 11 of 2033 and 6 of 2036.
        assertEquals(setOf(2025 to 6, 2028 to 5, 2031 to 3, 2033 to 11, 2036 to 6), months)
        assertTrue(leapDays > 140)
    }

    @Test fun outsideTheTableThereIsNoDate() {
        assertNull(LunarTable.lunarOf(LunarTable.FIRST - 1))
        assertNull(LunarTable.lunarOf(LunarTable.end))
    }

    @Test fun lunarDateUnderAnUpcomingDay() {
        assertEquals("17/11 âm lịch", Lunar.lunarShort(LunarDate(2026, 11, 17, false)))
        assertEquals("15/6 nhuận âm lịch", Lunar.lunarShort(LunarDate(2025, 6, 15, true)))
    }
}
