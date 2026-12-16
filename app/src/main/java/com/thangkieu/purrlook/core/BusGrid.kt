package com.thangkieu.purrlook.core

/**
 * How the buses widget lays out buses: up to [cols] columns side by side, each a list of lines.
 * With several stops, each stop is a block (its name, then one bus per line) and goes into the
 * column with the most room left, so a short stop leaves space for the next one under it.
 * With one stop there are no names, and its buses run down the first column, then the next.
 */
object BusGrid {
    sealed interface Line<out T>
    data class Heading(val stop: String) : Line<Nothing>
    data class Bus<T>(val item: T) : Line<T>

    /** [groups] are stops with their buses, in order. Each column comes back with at most [maxLines] lines. */
    fun <T> columns(groups: List<Pair<String, List<T>>>, cols: Int, maxLines: Int, headings: Boolean): List<List<Line<T>>> {
        val out = List(cols.coerceAtLeast(1)) { mutableListOf<Line<T>>() }
        val stops = groups.filter { it.second.isNotEmpty() }
        if (!headings) {
            stops.flatMap { it.second }.chunked(maxLines.coerceAtLeast(1)).zip(out).forEach { (items, col) ->
                items.forEach { col += Bus(it) }
            }
            return out
        }
        for ((stop, items) in stops) {
            // The column with the fewest lines so far, leftmost on a tie.
            val col = out.minBy { it.size }
            val room = maxLines - col.size
            // A stop name is only worth a line when at least one bus fits under it.
            if (room < 2) break
            col += Heading(stop)
            items.take(room - 1).forEach { col += Bus(it) }
        }
        return out
    }

    /** How many buses the columns show. */
    fun <T> shown(columns: List<List<Line<T>>>): Int = columns.sumOf { c -> c.count { it is Bus<*> } }
}
