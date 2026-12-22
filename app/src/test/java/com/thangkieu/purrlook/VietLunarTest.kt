package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.LunarDate
import com.thangkieu.purrlook.core.LunarTable
import com.thangkieu.purrlook.core.VietLunar
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * The Vietnamese calendar (UTC+7) against dates Vietnamese sites give, and against the Chinese table,
 * which it matches on every day of 2024 to 2036 except four months that start a day apart.
 */
class VietLunarTest {
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
    private fun at(y: Int, m: Int, d: Int) = VietLunar.lunarOf(day(y, m, d))

    @Test fun datesVietnameseSitesGive() {
        assertEquals(LunarDate(2026, 1, 1, false), at(2026, 2, 17))   // Tết Bính Ngọ
        assertEquals(LunarDate(2026, 7, 1, false), at(2026, 8, 13))   // vov.vn: mùng 1 tháng 7 is 13/8/2026
        assertEquals(LunarDate(2026, 7, 15, false), at(2026, 8, 27))  // vov.vn: Rằm tháng 7 is 27/8/2026
        assertEquals(LunarDate(2026, 11, 6, false), at(2026, 12, 14))
        assertEquals(LunarDate(2026, 11, 14, false), at(2026, 12, 22))
        assertEquals(LunarDate(2026, 12, 29, false), at(2027, 2, 5))  // vtcnews: tháng Chạp has 29 days
        assertEquals(LunarDate(2027, 1, 1, false), at(2027, 2, 6))    // vtcnews: Tết Đinh Mùi is 6/2/2027
        assertEquals(LunarDate(2028, 5, 1, true), VietLunar.lunarOf(day(2028, 6, 23)))
    }

    @Test fun matchesTheChineseTableExceptFourMonths() {
        // Months that start a day earlier in Vietnam (UTC+7) than in ICU's Chinese calendar.
        val apart = listOf(day(2027, 2, 6), day(2031, 4, 21), day(2032, 3, 11), day(2034, 9, 12))
        val differ = mutableListOf<LocalDate>()
        var d = LunarTable.FIRST
        while (d < LunarTable.end) {
            if (VietLunar.lunarOf(d) != LunarTable.lunarOf(d)) differ += LocalDate.ofEpochDay(d)
            d++
        }
        val starts = differ.filter { VietLunar.lunarOf(it.toEpochDay())!!.day == 1 }.map { it.toEpochDay() }
        assertEquals(apart, starts)
    }
}
