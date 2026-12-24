package com.thangkieu.purrlook.data

import android.content.Context
import com.thangkieu.purrlook.core.BusService
import com.thangkieu.purrlook.core.Geo
import com.thangkieu.purrlook.core.Lta
import com.thangkieu.purrlook.core.Stop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

object Transit {
    private val json = Json { ignoreUnknownKeys = true }

    private fun headers(key: String) = mapOf("AccountKey" to key.trim())

    /** Fetches next buses for every stop in every place, and the train service alerts. */
    suspend fun refresh(context: Context) {
        var state = Store.get(context)
        val key = state.ltaKey
        if (key.isBlank() && state.nearAt > state.nearFoundFor) {
            Store.update(context) { it.copy(nearNote = "Add your LTA key in Purr Widgets") }
        }
        // A new spot from a Near me tap: find the closest stops before fetching their buses.
        if (key.isNotBlank() && state.nearAt > state.nearFoundFor) {
            val spot = state.nearAt
            val all = runCatching { busStops(context, key) }.getOrDefault(emptyList())
            state = Store.update(context) { st ->
                if (all.isEmpty()) st.copy(nearNote = "Couldn't load the bus stop list from LTA")
                else st.copy(
                    nearStops = Geo.around(all, st.nearLat, st.nearLon),
                    nearFoundFor = spot,
                    nearNote = null,
                )
            }
        }
        val stops = (state.places.flatMap { p -> p.stops.map { it.code } } + state.nearStops.map { it.code }).distinct()
        if (key.isBlank()) {
            if (state.places.isNotEmpty()) {
                Store.update(context) { it.copy(transitError = "Add your LTA DataMall key in Transport") }
            }
            return
        }
        val arrivals: List<Pair<String, List<BusService>?>> = coroutineScope {
            stops.map { code ->
                async {
                    code to try {
                        Lta.parseBusArrival(Http.get(Lta.busArrivalUrl(code), headers(key)))
                    } catch (e: Exception) {
                        null
                    }
                }
            }.awaitAll()
        }
        var authProblem = false
        // Train alerts only matter when some place watches a line.
        val wantAlerts = state.places.any { it.lines.isNotEmpty() }
        val alerts = if (!wantAlerts) null else try {
            Lta.parseAlerts(Http.get(Lta.ALERTS_URL, headers(key)))
        } catch (e: HttpException) {
            if (e.code == 401 || e.code == 403) authProblem = true
            null
        } catch (e: Exception) {
            null
        }
        val fresh = arrivals.mapNotNull { (c, s) -> s?.let { c to it } }.toMap()
        val anyFailed = arrivals.any { it.second == null } || (wantAlerts && alerts == null)
        Store.update(context) { st ->
            st.copy(
                arrivals = st.arrivals.filterKeys { it in stops } + fresh,
                lineStatus = alerts ?: st.lineStatus,
                transitUpdatedAt = if (fresh.isNotEmpty() || alerts != null) System.currentTimeMillis() else st.transitUpdatedAt,
                transitError = when {
                    authProblem -> "LTA didn't accept the key. Check it in Transport."
                    anyFailed && fresh.isEmpty() && alerts == null -> "Couldn't reach LTA. Check your connection."
                    anyFailed -> "Some stops didn't update"
                    else -> null
                },
            )
        }
    }

    /** All of Singapore's bus stops, downloaded once from DataMall and kept on the phone. */
    suspend fun busStops(context: Context, key: String): List<Stop> = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, "bus_stops.json")
        val serializer = ListSerializer(Stop.serializer())
        if (file.exists() && System.currentTimeMillis() - file.lastModified() < 30L * 24 * 3600 * 1000) {
            runCatching { return@withContext json.decodeFromString(serializer, file.readText()) }
        }
        val all = mutableListOf<Stop>()
        var skip = 0
        while (skip < 20_000) {
            val page = Lta.parseBusStops(Http.get(Lta.busStopsUrl(skip), headers(key)))
            all += page
            if (page.size < Lta.PAGE_SIZE) break
            skip += Lta.PAGE_SIZE
        }
        if (all.isNotEmpty()) file.writeText(json.encodeToString(serializer, all))
        all
    }

    /** One stop's next buses, for the "Buses near me" sheet. Nothing is saved. */
    suspend fun arrivalsAt(key: String, code: String): List<BusService> =
        Lta.parseBusArrival(Http.get(Lta.busArrivalUrl(code), headers(key)))

    /** Checks a key by asking for one stop's buses. */
    suspend fun checkKey(key: String): Boolean = try {
        Http.get(Lta.busArrivalUrl("83139"), headers(key))
        true
    } catch (e: Exception) {
        false
    }
}
