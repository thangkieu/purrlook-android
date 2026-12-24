package com.thangkieu.purrlook.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.time.OffsetDateTime

/**
 * NEA's weather on data.gov.sg: the 2-hour forecast by town area, the 24-hour forecast by region,
 * the 4-day outlook, heat stress (WBGT) and air temperature readings. Free, no key needed.
 *
 * The readers are lenient on purpose: they look a field up by its snake_case or camelCase name and
 * take a number written as text, so a small change on NEA's side shows less, not nothing.
 */
object Nea {
    private const val BASE = "https://api-open.data.gov.sg/v2/real-time/api"
    const val TWO_HOUR_URL = "$BASE/two-hr-forecast"
    const val DAY_URL = "$BASE/twenty-four-hr-forecast"
    const val FOUR_DAY_URL = "$BASE/four-day-outlook"
    const val HEAT_URL = "$BASE/weather?api=wbgt"
    const val TEMP_URL = "$BASE/air-temperature"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** The 47 town areas with their map points, and each one's forecast for the next 2 hours. */
    fun parseTwoHour(body: String): TwoHour {
        val data = data(body)
        val areas = data.list("area_metadata", "areaMetadata").mapNotNull { a ->
            val o = a as? JsonObject ?: return@mapNotNull null
            val name = o.text("name") ?: return@mapNotNull null
            val at = o.obj("label_location", "labelLocation", "location")
            WArea(name, at?.number("latitude") ?: 0.0, at?.number("longitude") ?: 0.0)
        }
        val item = data.list("items", "records").firstOrNull() as? JsonObject
        val forecasts = item?.list("forecasts").orEmpty().mapNotNull { f ->
            val o = f as? JsonObject ?: return@mapNotNull null
            val area = o.text("area") ?: return@mapNotNull null
            val text = o.text("forecast") ?: (o["forecast"] as? JsonObject)?.text("text") ?: return@mapNotNull null
            area to text
        }.toMap()
        val end = item?.obj("valid_period", "validPeriod")?.text("end")?.let(::time) ?: 0L
        return TwoHour(areas, forecasts, end)
    }

    /** Today: the island-wide low and high, and words for each region in parts of the day. */
    fun parseDay(body: String): Day {
        val data = data(body)
        val rec = (data.list("records", "items").firstOrNull() as? JsonObject) ?: data
        val general = rec.obj("general")
        val temp = general?.obj("temperature")
        val text = general?.let { g -> (g["forecast"] as? JsonObject)?.text("text") ?: g.text("forecast") }.orEmpty()
        val periods = rec.list("periods").mapNotNull { p ->
            val o = p as? JsonObject ?: return@mapNotNull null
            val period = o.obj("timePeriod", "time")
            val start = period?.text("start")?.let(::time) ?: 0L
            val label = period?.text("text").orEmpty()
            val regions = o.obj("regions")?.entries?.mapNotNull { (k, v) ->
                val words = when (v) {
                    is JsonObject -> v.text("text")
                    is JsonPrimitive -> v.content
                    else -> null
                }
                words?.let { k.lowercase() to it }
            }?.toMap().orEmpty()
            WPeriod(start, label, regions)
        }
        return Day(temp?.number("low")?.toInt(), temp?.number("high")?.toInt(), text, periods)
    }

    /** The next four days, island-wide. */
    fun parseFourDay(body: String): List<WDay> {
        val data = data(body)
        val rec = (data.list("records", "items").firstOrNull() as? JsonObject) ?: data
        return rec.list("forecasts").mapNotNull { f ->
            val o = f as? JsonObject ?: return@mapNotNull null
            val temp = o.obj("temperature")
            val words = (o["forecast"] as? JsonObject)?.let { it.text("text") ?: it.text("summary") } ?: o.text("forecast")
            val day = o.text("day") ?: o.text("date") ?: return@mapNotNull null
            WDay(day, words.orEmpty(), temp?.number("low")?.toInt(), temp?.number("high")?.toInt())
        }
    }

    /** Heat stress at each station: WBGT in °C and NEA's level, Low, Moderate or High. */
    fun parseHeat(body: String): List<HeatReading> {
        val data = data(body)
        val rec = (data.list("records", "items").firstOrNull() as? JsonObject) ?: data
        val readings = rec.obj("item")?.list("readings") ?: rec.list("readings")
        return readings.mapNotNull { r ->
            val o = r as? JsonObject ?: return@mapNotNull null
            val station = o.obj("station")
            val at = o.obj("location")
            val level = o.text("heatStress", "heat_stress") ?: return@mapNotNull null
            HeatReading(
                name = station?.text("name").orEmpty(),
                town = station?.text("townCenter", "town_center", "town").orEmpty(),
                lat = at?.number("latitude") ?: 0.0,
                lon = at?.number("longitude") ?: 0.0,
                wbgt = o.number("wbgt"),
                level = level.trim().replaceFirstChar { it.uppercase() },
            )
        }
    }

    /** Air temperature now at each station. */
    fun parseTemps(body: String): List<TempReading> {
        val data = data(body)
        val stations = data.list("stations").mapNotNull { s ->
            val o = s as? JsonObject ?: return@mapNotNull null
            val id = o.text("id", "deviceId", "device_id") ?: return@mapNotNull null
            val at = o.obj("location", "labelLocation")
            id to Triple(o.text("name").orEmpty(), at?.number("latitude") ?: 0.0, at?.number("longitude") ?: 0.0)
        }.toMap()
        val latest = data.list("readings", "items").firstOrNull() as? JsonObject ?: return emptyList()
        return latest.list("data", "readings").mapNotNull { r ->
            val o = r as? JsonObject ?: return@mapNotNull null
            val id = o.text("stationId", "station_id") ?: return@mapNotNull null
            val value = o.number("value") ?: return@mapNotNull null
            val s = stations[id] ?: return@mapNotNull null
            TempReading(s.first, s.second, s.third, value)
        }
    }

    /** NEA wraps every answer in {"code":0,"data":{…}}; older answers had no wrapper. */
    private fun data(body: String): JsonObject {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return JsonObject(emptyMap())
        return root["data"] as? JsonObject ?: root
    }

    private fun time(s: String): Long? = runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrNull()

    private fun JsonObject.pick(vararg keys: String): JsonElement? = keys.firstNotNullOfOrNull { this[it] }
    private fun JsonObject.list(vararg keys: String): List<JsonElement> = (pick(*keys) as? JsonArray).orEmpty()
    private fun JsonObject.obj(vararg keys: String): JsonObject? = pick(*keys) as? JsonObject
    private fun JsonObject.text(vararg keys: String): String? = (pick(*keys) as? JsonPrimitive)?.takeIf { it.isString || it.content != "null" }?.content?.takeIf { it.isNotBlank() }
    private fun JsonObject.number(vararg keys: String): Double? = (pick(*keys) as? JsonPrimitive)?.let { it.doubleOrNull ?: it.content.trim().toDoubleOrNull() }

    /** Which of NEA's five regions a point is in, by the nearest region centre. Good enough for a forecast. */
    fun region(lat: Double, lon: Double): String =
        REGIONS.minBy { (_, p) -> Geo.metres(lat, lon, p.first, p.second) }.key

    /** Rough centres of NEA's forecast regions. */
    private val REGIONS = mapOf(
        "central" to (1.3521 to 103.8198),
        "north" to (1.4180 to 103.8200),
        "east" to (1.3530 to 103.9440),
        "west" to (1.3500 to 103.7000),
        "south" to (1.2800 to 103.8300),
    )

    /** Which picture fits a forecast's words. */
    fun sky(words: String): Sky {
        val w = words.lowercase()
        val night = "night" in w
        return when {
            "thunder" in w -> Sky.Thunder
            "shower" in w || "rain" in w || "drizzle" in w -> Sky.Rain
            "partly" in w -> if (night) Sky.PartlyNight else Sky.Partly
            "cloud" in w || "overcast" in w || "haz" in w || "mist" in w || "fog" in w -> Sky.Cloud
            night -> Sky.Moon
            else -> Sky.Sun
        }
    }

    /** "Partly Cloudy (Day)" reads as "Partly cloudy". */
    fun plain(words: String): String {
        val s = words.replace(Regex("\\s*\\((day|night)\\)", RegexOption.IGNORE_CASE), "").trim()
        return s.lowercase().replaceFirstChar { it.uppercase() }
    }

    /** "Thursday" reads as "Thu"; a date such as 2026-12-24 reads as its weekday. */
    fun shortDay(day: String): String {
        runCatching { return java.time.LocalDate.parse(day.take(10)).dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() } }
        return day.take(3).replaceFirstChar { it.uppercase() }
    }
}

enum class Sky { Sun, Moon, Partly, PartlyNight, Cloud, Rain, Thunder }

@Serializable
data class WArea(val name: String, val lat: Double, val lon: Double)

data class TwoHour(val areas: List<WArea>, val forecasts: Map<String, String>, val end: Long)

data class Day(val low: Int?, val high: Int?, val text: String, val periods: List<WPeriod>)

@Serializable
data class WPeriod(
    /** When this part of the day starts, in milliseconds since 1970. */
    val start: Long = 0,
    /** NEA's own words for the time, such as "6 am to Midday 22 Dec". */
    val label: String = "",
    /** Forecast words by region: north, south, east, west, central. */
    val regions: Map<String, String> = emptyMap(),
)

@Serializable
data class WDay(val day: String, val text: String, val low: Int? = null, val high: Int? = null)

@Serializable
data class HeatReading(val name: String, val town: String, val lat: Double, val lon: Double, val wbgt: Double?, val level: String)

@Serializable
data class TempReading(val name: String, val lat: Double, val lon: Double, val value: Double)

/** The last weather Purr Widgets fetched from NEA. */
@Serializable
data class Weather(
    val areas: List<WArea> = emptyList(),
    /** The next 2 hours, by area name. */
    val nowcast: Map<String, String> = emptyMap(),
    /** When that 2-hour forecast runs out. */
    val nowcastEnd: Long = 0,
    val low: Int? = null,
    val high: Int? = null,
    val dayText: String = "",
    val periods: List<WPeriod> = emptyList(),
    val days: List<WDay> = emptyList(),
    val heat: List<HeatReading> = emptyList(),
    val temps: List<TempReading> = emptyList(),
    val updatedAt: Long = 0,
) {
    fun area(name: String?): WArea? = areas.firstOrNull { it.name == name }

    /** The area nearest a point. */
    fun nearestArea(lat: Double, lon: Double): WArea? =
        areas.filter { it.lat != 0.0 || it.lon != 0.0 }.minByOrNull { Geo.metres(lat, lon, it.lat, it.lon) }

    fun nearestHeat(lat: Double, lon: Double): HeatReading? =
        heat.filter { it.lat != 0.0 || it.lon != 0.0 }.minByOrNull { Geo.metres(lat, lon, it.lat, it.lon) } ?: heat.firstOrNull()

    fun nearestTemp(lat: Double, lon: Double): TempReading? =
        temps.filter { it.lat != 0.0 || it.lon != 0.0 }.minByOrNull { Geo.metres(lat, lon, it.lat, it.lon) }

    /** Today's parts of the day that haven't ended yet, at most three. */
    fun periodsFrom(now: Long): List<WPeriod> {
        val sorted = periods.sortedBy { it.start }
        val current = sorted.indexOfLast { it.start in 1..now }.coerceAtLeast(0)
        return sorted.drop(current).take(3)
    }
}

/** A part of the day's short name, from when it starts. */
fun partOfDay(start: Long): String {
    if (start == 0L) return ""
    val h = java.time.Instant.ofEpochMilli(start).atZone(java.time.ZoneId.of("Asia/Singapore")).hour
    return when (h) {
        in 5..10 -> "Morning"
        in 11..16 -> "Afternoon"
        in 17..20 -> "Evening"
        else -> "Night"
    }
}
