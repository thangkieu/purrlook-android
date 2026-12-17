package com.thangkieu.purrlook.core

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object Geo {
    /** Distance in metres between two points on Earth. */
    fun metres(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }

    fun nearest(stops: List<Stop>, lat: Double, lon: Double, count: Int = 8): List<Pair<Stop, Int>> =
        stops.asSequence()
            .filter { it.lat != 0.0 || it.lon != 0.0 }
            .map { it to metres(lat, lon, it.lat, it.lon).toInt() }
            .sortedBy { it.second }
            .take(count)
            .toList()

    /**
     * The stops for a Near me widget: up to [count] within [radius] metres, so both sides of the road
     * show, and always the closest one even when it's further away.
     */
    fun around(stops: List<Stop>, lat: Double, lon: Double, count: Int = 4, radius: Int = 400): List<Stop> {
        val near = nearest(stops, lat, lon, count)
        return near.filterIndexed { i, (_, m) -> i == 0 || m <= radius }.map { it.first }
    }

    /**
     * The stops for the "Buses near me" sheet: up to [count] within [radius] metres, nearest first,
     * with how far each is. The closest stop always shows, even when it's further away.
     */
    fun walk(stops: List<Stop>, lat: Double, lon: Double, count: Int = 6, radius: Int = 500): List<Pair<Stop, Int>> =
        nearest(stops, lat, lon, count).filterIndexed { i, (_, m) -> i == 0 || m <= radius }

    /** Stops whose code, name or road matches what you typed. */
    fun search(stops: List<Stop>, query: String, count: Int = 12): List<Stop> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return stops.filter { it.code == q }.ifEmpty {
            stops.filter {
                it.code.startsWith(q) || it.name.lowercase().contains(q) || it.road.lowercase().contains(q)
            }
        }.take(count)
    }
}
