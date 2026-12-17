package com.thangkieu.purrlook.core

/**
 * Favourite buses. A favourite is a bus number, so starring 66 marks 66 at every stop.
 * In each stop's list the favourites come first, in the order you starred them, then the rest as before.
 */
object Favs {
    fun order(services: List<BusService>, favs: List<String>): List<BusService> {
        if (favs.isEmpty()) return services
        val rank = favs.withIndex().associate { (i, no) -> no to i }
        val (fav, rest) = services.partition { it.no in rank }
        return fav.sortedBy { rank.getValue(it.no) } + rest
    }

    /** Stars [no] (added at the end, so it sits after earlier favourites) or unstars it. */
    fun toggle(favs: List<String>, no: String): List<String> = if (no in favs) favs - no else favs + no

    /** Key of one highlighted bus row: the bus at one stop. */
    fun rowKey(stopCode: String, no: String) = "$stopCode|$no"
}
