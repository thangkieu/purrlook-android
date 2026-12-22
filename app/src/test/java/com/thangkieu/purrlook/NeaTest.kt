package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.Nea
import com.thangkieu.purrlook.core.Sky
import com.thangkieu.purrlook.core.Weather
import com.thangkieu.purrlook.core.WArea
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Samples shaped like NEA's answers as their dataset pages and open clients describe them. They were
 * written by hand, not copied from a live answer, so the readers also accept the other spellings.
 */
class NeaTest {
    private val twoHour = """
        {"code":0,"errorMsg":"","data":{
          "area_metadata":[
            {"name":"Tampines","label_location":{"latitude":1.345,"longitude":103.944}},
            {"name":"Bishan","label_location":{"latitude":1.350772,"longitude":103.839}}],
          "items":[{"update_timestamp":"2026-12-22T09:38:00+08:00","timestamp":"2026-12-22T09:30:00+08:00",
            "valid_period":{"start":"2026-12-22T09:30:00+08:00","end":"2026-12-22T11:30:00+08:00","text":"9.30 am to 11.30 am"},
            "forecasts":[{"area":"Tampines","forecast":"Showers"},{"area":"Bishan","forecast":"Partly Cloudy (Day)"}]}]}}
    """.trimIndent()

    private val day = """
        {"code":0,"data":{"records":[{"date":"2026-12-22","updatedTimestamp":"2026-12-22T05:46:00+08:00",
          "general":{"temperature":{"low":25,"high":33,"unit":"Degrees Celsius"},
            "relativeHumidity":{"low":60,"high":95,"unit":"Percentage"},
            "forecast":{"code":"TL","text":"Thundery Showers"},
            "validPeriod":{"start":"2026-12-22T06:00:00+08:00","end":"2026-12-23T06:00:00+08:00","text":"6 AM 22 Dec to 6 AM 23 Dec"}},
          "periods":[
            {"timePeriod":{"start":"2026-12-22T06:00:00+08:00","end":"2026-12-22T12:00:00+08:00","text":"6 am to Midday 22 Dec"},
             "regions":{"west":{"code":"PC","text":"Partly Cloudy (Day)"},"east":{"code":"CL","text":"Cloudy"},"central":{"code":"CL","text":"Cloudy"},"south":{"code":"PC","text":"Partly Cloudy (Day)"},"north":{"code":"CL","text":"Cloudy"}}},
            {"timePeriod":{"start":"2026-12-22T12:00:00+08:00","end":"2026-12-22T18:00:00+08:00","text":"Midday to 6 pm 22 Dec"},
             "regions":{"west":{"code":"TL","text":"Thundery Showers"},"east":{"code":"TL","text":"Thundery Showers"},"central":{"code":"TL","text":"Thundery Showers"},"south":{"code":"TL","text":"Thundery Showers"},"north":{"code":"TL","text":"Thundery Showers"}}}]}]}}
    """.trimIndent()

    private val fourDay = """
        {"code":0,"data":{"records":[{"date":"2026-12-22","forecasts":[
          {"day":"Tuesday","timestamp":"2026-12-23T00:00:00+08:00","temperature":{"low":25,"high":33},"forecast":{"summary":"Thundery showers","code":"TL","text":"Thundery Showers"}},
          {"day":"Wednesday","temperature":{"low":24,"high":32},"forecast":{"text":"Showers"}}]}]}}
    """.trimIndent()

    private val heat = """
        {"code":0,"data":{"records":[{"datetime":"2026-12-22T09:30:00+08:00","item":{"isStationData":true,"type":"observation",
          "readings":[
            {"location":{"latitude":"1.3524","longitude":"103.9435"},"station":{"id":"S43","name":"Tampines Station","townCenter":"Tampines"},"wbgt":"31.2","heatStress":"Moderate"},
            {"location":{"latitude":1.33,"longitude":103.7},"station":{"id":"S50","name":"West Station","townCenter":"Jurong"},"wbgt":29.0,"heatStress":"low"}]}}]}}
    """.trimIndent()

    private val temps = """
        {"code":0,"data":{"stations":[
            {"id":"S24","deviceId":"S24","name":"Upper Changi Road North","location":{"latitude":1.3678,"longitude":103.9826}},
            {"id":"S109","deviceId":"S109","name":"Ang Mo Kio Avenue 5","location":{"latitude":1.3764,"longitude":103.8492}}],
          "readings":[{"timestamp":"2026-12-22T09:40:00+08:00","data":[{"stationId":"S24","value":31.2},{"stationId":"S109","value":29.6}]}],
          "readingType":"DBT 1M F","readingUnit":"deg C"}}
    """.trimIndent()

    @Test fun readsTheTwoHourForecastByArea() {
        val t = Nea.parseTwoHour(twoHour)
        assertEquals(listOf("Tampines", "Bishan"), t.areas.map { it.name })
        assertEquals("Showers", t.forecasts["Tampines"])
        assertTrue(t.end > 0)
    }

    @Test fun readsTodayByRegion() {
        val d = Nea.parseDay(day)
        assertEquals(25, d.low)
        assertEquals(33, d.high)
        assertEquals(2, d.periods.size)
        assertEquals("Thundery Showers", d.periods[1].regions["east"])
    }

    @Test fun readsTheNextFourDays() {
        val days = Nea.parseFourDay(fourDay)
        assertEquals(2, days.size)
        assertEquals("Thundery Showers", days[0].text)
        assertEquals(32, days[1].high)
        assertEquals("Tue", Nea.shortDay(days[0].day))
    }

    @Test fun readsHeatWithNumbersWrittenAsText() {
        val h = Nea.parseHeat(heat)
        assertEquals(2, h.size)
        assertEquals(31.2, h[0].wbgt!!, 0.01)
        assertEquals("Moderate", h[0].level)
        assertEquals("Low", h[1].level)
        assertEquals(1.3524, h[0].lat, 0.0001)
    }

    @Test fun readsAirTemperatureByStation() {
        val t = Nea.parseTemps(temps)
        assertEquals(2, t.size)
        assertEquals(31.2, t.first { it.name.startsWith("Upper Changi") }.value, 0.01)
    }

    @Test fun oldAnswersWithoutTheDataWrapperStillRead() {
        val old = """{"area_metadata":[{"name":"Bedok","label_location":{"latitude":1.32,"longitude":103.92}}],
            "items":[{"forecasts":[{"area":"Bedok","forecast":"Light Rain"}],"valid_period":{"start":"2026-12-22T09:30:00+08:00","end":"2026-12-22T11:30:00+08:00"}}]}"""
        assertEquals("Light Rain", Nea.parseTwoHour(old).forecasts["Bedok"])
    }

    @Test fun brokenAnswersGiveNothingRatherThanCrash() {
        assertTrue(Nea.parseTwoHour("{}").forecasts.isEmpty())
        assertTrue(Nea.parseHeat("""{"data":{}}""").isEmpty())
        assertNull(Nea.parseDay("[]").high)
    }

    @Test fun picksAPictureFromTheWords() {
        assertEquals(Sky.Thunder, Nea.sky("Thundery Showers"))
        assertEquals(Sky.Rain, Nea.sky("Light Rain"))
        assertEquals(Sky.PartlyNight, Nea.sky("Partly Cloudy (Night)"))
        assertEquals(Sky.Partly, Nea.sky("Partly Cloudy (Day)"))
        assertEquals(Sky.Cloud, Nea.sky("Cloudy"))
        assertEquals(Sky.Moon, Nea.sky("Fair (Night)"))
        assertEquals(Sky.Sun, Nea.sky("Fair & Warm"))
        assertEquals("Partly cloudy", Nea.plain("Partly Cloudy (Day)"))
    }

    @Test fun findsTheNearestAreaAndRegion() {
        val w = Weather(areas = listOf(WArea("Tampines", 1.345, 103.944), WArea("Bishan", 1.3508, 103.839)))
        assertEquals("Tampines", w.nearestArea(1.353, 103.95)?.name)
        assertEquals("east", Nea.region(1.345, 103.944))
        assertEquals("central", Nea.region(1.3508, 103.839))
        assertEquals("west", Nea.region(1.34, 103.70))
    }
}
