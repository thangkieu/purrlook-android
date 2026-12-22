package com.thangkieu.purrlook.core

import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * The Vietnamese lunar calendar, worked out for Vietnam's time zone (UTC+7) with Hồ Ngọc Đức's
 * astronomical method, the one Vietnamese calendars use. The Chinese calendar (ICU, and [LunarTable])
 * uses UTC+8, so a new moon late in the evening can start a month a day later there: Tết Đinh Mùi is
 * 6/2/2027 in Vietnam but 7/2/2027 in ICU.
 */
object VietLunar : LunarSource {
    private const val TZ = 7.0

    private fun int(d: Double): Long = floor(d).toLong()

    private fun jdFromDate(dd: Int, mm: Int, yy: Int): Long {
        val a = int((14 - mm) / 12.0)
        val y = yy + 4800 - a
        val m = mm + 12 * a - 3
        var jd = dd + int((153 * m + 2) / 5.0) + 365 * y + int(y / 4.0) - int(y / 100.0) + int(y / 400.0) - 32045
        if (jd < 2299161) jd = dd + int((153 * m + 2) / 5.0) + 365 * y + int(y / 4.0) - 32083
        return jd
    }

    /** The moment of the [k]th new moon after 1900-01-01, as a Julian day. */
    private fun newMoon(k: Long): Double {
        val t = k / 1236.85
        val t2 = t * t
        val t3 = t2 * t
        val dr = PI / 180
        var jd1 = 2415020.75933 + 29.53058868 * k + 0.0001178 * t2 - 0.000000155 * t3
        jd1 += 0.00033 * sin((166.56 + 132.87 * t - 0.009173 * t2) * dr)
        val m = 359.2242 + 29.10535608 * k - 0.0000333 * t2 - 0.00000347 * t3
        val mpr = 306.0253 + 385.81691806 * k + 0.0107306 * t2 + 0.00001236 * t3
        val f = 21.2964 + 390.67050646 * k - 0.0016528 * t2 - 0.00000239 * t3
        var c1 = (0.1734 - 0.000393 * t) * sin(m * dr) + 0.0021 * sin(2 * dr * m)
        c1 = c1 - 0.4068 * sin(mpr * dr) + 0.0161 * sin(dr * 2 * mpr)
        c1 = c1 - 0.0004 * sin(dr * 3 * mpr)
        c1 = c1 + 0.0104 * sin(dr * 2 * f) - 0.0051 * sin(dr * (m + mpr))
        c1 = c1 - 0.0074 * sin(dr * (m - mpr)) + 0.0004 * sin(dr * (2 * f + m))
        c1 = c1 - 0.0004 * sin(dr * (2 * f - m)) - 0.0006 * sin(dr * (2 * f + mpr))
        c1 = c1 + 0.0010 * sin(dr * (2 * f - mpr)) + 0.0005 * sin(dr * (2 * mpr + m))
        val deltat = if (t < -11) 0.001 + 0.000839 * t + 0.0002261 * t2 - 0.00000845 * t3 - 0.000000081 * t * t3
        else -0.000278 + 0.000265 * t + 0.000262 * t2
        return jd1 + c1 - deltat
    }

    private fun sunLongitude(jdn: Double): Double {
        val t = (jdn - 2451545.0) / 36525
        val t2 = t * t
        val dr = PI / 180
        val m = 357.52910 + 35999.05030 * t - 0.0001559 * t2 - 0.00000048 * t * t2
        val l0 = 280.46645 + 36000.76983 * t + 0.0003032 * t2
        var dl = (1.914600 - 0.004817 * t - 0.000014 * t2) * sin(dr * m)
        dl += (0.019993 - 0.000101 * t) * sin(dr * 2 * m) + 0.000290 * sin(dr * 3 * m)
        var l = (l0 + dl) * dr
        l -= PI * 2 * int(l / (PI * 2))
        return l
    }

    private fun newMoonDay(k: Long): Long = int(newMoon(k) + 0.5 + TZ / 24)
    private fun sunSector(dayNumber: Long): Long = int(sunLongitude(dayNumber - 0.5 - TZ / 24) / PI * 6)

    private fun lunarMonth11(yy: Int): Long {
        val off = jdFromDate(31, 12, yy) - 2415021
        val k = int(off / 29.530588853)
        var nm = newMoonDay(k)
        if (sunSector(nm) >= 9) nm = newMoonDay(k - 1)
        return nm
    }

    private fun leapMonthOffset(a11: Long): Int {
        val k = int((a11 - 2415021.076998695) / 29.530588853 + 0.5)
        var last: Long
        var i = 1
        var arc = sunSector(newMoonDay(k + i))
        do {
            last = arc
            i++
            arc = sunSector(newMoonDay(k + i))
        } while (arc != last && i < 14)
        return i - 1
    }

    override fun lunarOf(epochDay: Long): LunarDate? = runCatching {
        val date = LocalDate.ofEpochDay(epochDay)
        val dayNumber = jdFromDate(date.dayOfMonth, date.monthValue, date.year)
        val k = int((dayNumber - 2415021.076998695) / 29.530588853)
        var monthStart = newMoonDay(k + 1)
        if (monthStart > dayNumber) monthStart = newMoonDay(k)
        var a11 = lunarMonth11(date.year)
        var b11 = a11
        var lunarYear: Int
        if (a11 >= monthStart) {
            lunarYear = date.year
            a11 = lunarMonth11(date.year - 1)
        } else {
            lunarYear = date.year + 1
            b11 = lunarMonth11(date.year + 1)
        }
        val lunarDay = (dayNumber - monthStart + 1).toInt()
        val diff = int((monthStart - a11) / 29.0).toInt()
        var leap = false
        var lunarMonth = diff + 11
        if (b11 - a11 > 365) {
            val leapDiff = leapMonthOffset(a11)
            if (diff >= leapDiff) {
                lunarMonth = diff + 10
                if (diff == leapDiff) leap = true
            }
        }
        if (lunarMonth > 12) lunarMonth -= 12
        if (lunarMonth >= 11 && diff < 4) lunarYear -= 1
        LunarDate(lunarYear, lunarMonth, lunarDay, leap)
    }.getOrNull()
}
