package com.thangkieu.purrlook.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.time.OffsetDateTime

/** LTA DataMall: live bus arrivals, bus stops and train service alerts. Each call needs your AccountKey. */
object Lta {
    private const val BASE = "https://datamall2.mytransport.sg/ltaodataservice"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun busArrivalUrl(stopCode: String) = "$BASE/v3/BusArrival?BusStopCode=$stopCode"
    fun busStopsUrl(skip: Int) = "$BASE/BusStops?\$skip=$skip"
    const val ALERTS_URL = "$BASE/TrainServiceAlerts"
    const val PAGE_SIZE = 500

    /** MRT and LRT lines as DataMall names them, with everyday names. */
    val LINES = linkedMapOf(
        "NSL" to "North-South",
        "EWL" to "East-West",
        "NEL" to "North East",
        "CCL" to "Circle",
        "DTL" to "Downtown",
        "TEL" to "Thomson-East Coast",
        "BPL" to "Bukit Panjang LRT",
        "SLRT" to "Sengkang LRT",
        "PLRT" to "Punggol LRT",
    )

    fun parseBusArrival(body: String): List<BusService> {
        val services = json.parseToJsonElement(body).arr("Services") ?: return emptyList()
        return services.mapNotNull { s ->
            val o = s as? JsonObject ?: return@mapNotNull null
            val no = o.str("ServiceNo") ?: return@mapNotNull null
            val next = listOf("NextBus", "NextBus2", "NextBus3").mapNotNull { o[it] as? JsonObject }
            val buses = next.mapNotNull { bus ->
                bus.str("EstimatedArrival")?.let(::parseTime)?.let { it to (bus.str("Type") ?: "") }
            }.sortedBy { it.first }
            BusService(
                no = no,
                arrivals = buses.map { it.first },
                load = next.firstOrNull()?.str("Load") ?: "",
                types = buses.map { it.second },
            )
        }.sortedWith(compareBy({ serviceSortKey(it.no) }, { it.no }))
    }

    fun parseBusStops(body: String): List<Stop> {
        val value = json.parseToJsonElement(body).arr("value") ?: return emptyList()
        return value.mapNotNull { v ->
            val o = v as? JsonObject ?: return@mapNotNull null
            val code = o.str("BusStopCode") ?: return@mapNotNull null
            Stop(
                code = code,
                name = o.str("Description") ?: code,
                road = o.str("RoadName") ?: "",
                lat = o.num("Latitude") ?: 0.0,
                lon = o.num("Longitude") ?: 0.0,
            )
        }
    }

    /** DataMall has sent this as one object and, in older versions, as a list holding one. */
    fun parseAlerts(body: String): LineStatus {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return LineStatus(false)
        val value = when (val v = root["value"]) {
            is JsonObject -> v
            is JsonArray -> v.firstOrNull() as? JsonObject
            else -> null
        } ?: return LineStatus(false)
        val status = (value["Status"] as? JsonPrimitive)?.intOrNull ?: 1
        val lines = (value["AffectedSegments"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("Line") }
            .distinct()
        val message = (value["Message"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.str("Content") }
            .joinToString("\n")
        return LineStatus(disrupted = status == 2 || lines.isNotEmpty(), lines = lines, message = message)
    }

    /** Whether a disruption touches any of the lines you watch. CEL and CGL are branches of CCL and EWL. */
    fun affects(status: LineStatus?, watched: List<String>): List<String> {
        if (status == null || !status.disrupted) return emptyList()
        if (status.lines.isEmpty()) return watched
        val parent = mapOf("CEL" to "CCL", "CGL" to "EWL")
        return status.lines.map { parent[it] ?: it }.filter { it in watched }.distinct()
    }

    private fun parseTime(s: String): Long? = try {
        OffsetDateTime.parse(s).toInstant().toEpochMilli()
    } catch (e: Exception) {
        null
    }

    private fun serviceSortKey(no: String): Int = no.takeWhile { it.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE
}
