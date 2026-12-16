package com.thangkieu.purrlook.core

/**
 * How the buses widget lays out buses: rows of up to [cols] buses side by side, with a stop's
 * name above its buses when a place has more than one stop.
 */
object BusGrid {
    sealed interface Line<out T>
    data class Heading(val stop: String) : Line<Nothing>
    data class Cells<T>(val items: List<T>) : Line<T>

    /** [groups] are stops with their buses, in order. At most [maxLines] lines come back. */
    fun <T> plan(groups: List<Pair<String, List<T>>>, cols: Int, maxLines: Int, headings: Boolean): List<Line<T>> {
        val out = mutableListOf<Line<T>>()
        val width = cols.coerceAtLeast(1)
        for ((stop, items) in groups) {
            if (items.isEmpty()) continue
            if (headings) {
                // A stop name is only worth a line when at least one row of its buses fits under it.
                if (out.size + 2 > maxLines) break
                out += Heading(stop)
            }
            for (row in items.chunked(width)) {
                if (out.size >= maxLines) return out
                out += Cells(row)
            }
        }
        return out
    }

    /** How many buses the plan shows, to say how many more there are. */
    fun <T> shown(lines: List<Line<T>>): Int = lines.sumOf { if (it is Cells<*>) it.items.size else 0 }
}
