package com.thangkieu.purrlook.core

import kotlinx.serialization.Serializable

/** Everything Purrlook keeps: your choices plus the last prices and arrivals it fetched. */
@Serializable
data class AppState(
    /** Your lists of tickers. The stock widget shows one list at a time; its arrows change list. */
    val watchlists: List<Watchlist> = emptyList(),
    /** Build 1 kept one list here. Moved into [watchlists] when the app first reads it. */
    val watchlist: List<String> = listOf("VUAA.L"),
    /** Names seen when a ticker was added, used until a price brings the feed's own name. */
    val names: Map<String, String> = emptyMap(),
    /** Light, Dark, or follow the phone (System). Applies to the app and the widgets. */
    val themeMode: ThemeMode = ThemeMode.System,
    val quotes: Map<String, Quote> = emptyMap(),
    val quotesUpdatedAt: Long = 0,
    val stocksError: String? = null,

    /** Your own LTA DataMall key. Kept only on the phone. */
    val ltaKey: String = "",
    val places: List<Place> = emptyList(),
    /** Next buses by bus stop code. */
    val arrivals: Map<String, List<BusService>> = emptyMap(),
    val lineStatus: LineStatus? = null,
    val transitUpdatedAt: Long = 0,
    val transitError: String? = null,

    val albums: List<Album> = listOf(Album(id = "fav", name = "Favourites")),
    val slideAuto: Boolean = true,
    val shuffle: Boolean = false,
    val fill: Boolean = true,

    /** Which album or place each widget on the home screen shows, by widget id. */
    val widgetAlbum: Map<Int, String> = emptyMap(),
    val widgetPlace: Map<Int, String> = emptyMap(),
) {
    /** Every ticker in any list, each once. */
    val symbols: List<String> get() = watchlists.flatMap { it.symbols }.distinct()

    /** Moves build 1's single list into [watchlists], and makes sure there is always at least one list. */
    fun migrated(): AppState = when {
        watchlists.isNotEmpty() -> if (watchlist.isEmpty()) this else copy(watchlist = emptyList())
        else -> copy(watchlists = listOf(Watchlist(id = "main", name = "Watchlist", symbols = watchlist)), watchlist = emptyList())
    }

    fun list(id: String?): Watchlist? = watchlists.firstOrNull { it.id == id }

    fun updateList(id: String, change: (Watchlist) -> Watchlist): AppState =
        copy(watchlists = watchlists.map { if (it.id == id) change(it) else it })

    fun placeFor(widgetId: Int): Place? =
        widgetPlace[widgetId]?.let { id -> places.firstOrNull { it.id == id } } ?: places.firstOrNull()

    fun albumFor(widgetId: Int): Album? =
        widgetAlbum[widgetId]?.let { id -> albums.firstOrNull { it.id == id } } ?: albums.firstOrNull()

    fun displayName(symbol: String): String = quotes[symbol]?.name?.takeIf { it.isNotBlank() } ?: names[symbol] ?: ""
}

@Serializable
data class Quote(
    val symbol: String,
    val name: String = "",
    val price: Double,
    val previousClose: Double? = null,
    val currency: String = "",
    /** When the exchange last traded, in seconds since 1970. */
    val marketTime: Long = 0,
    val exchange: String = "",
    /** Today's prices, oldest first, about every 5 minutes, for the chart. */
    val points: List<Double> = emptyList(),
) {
    val change: Double? get() = previousClose?.takeIf { it > 0 }?.let { price - it }
    val changePercent: Double? get() = previousClose?.takeIf { it > 0 }?.let { (price - it) / it * 100 }
}

@Serializable
data class SearchHit(val symbol: String, val name: String, val exchange: String, val type: String = "")

@Serializable
data class Place(
    val id: String,
    val name: String,
    val stops: List<Stop> = emptyList(),
    /** MRT and LRT line codes to watch for disruptions, such as EWL or NSL. */
    val lines: List<String> = emptyList(),
)

@Serializable
data class Stop(
    val code: String,
    val name: String,
    val road: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    /** Bus numbers you chose to hide at this stop. */
    val hidden: List<String> = emptyList(),
)

@Serializable
data class BusService(
    val no: String,
    /** Estimated arrival times, in milliseconds since 1970. */
    val arrivals: List<Long> = emptyList(),
    /** SEA seats available, SDA standing available, LSD limited standing. */
    val load: String = "",
)

@Serializable
data class LineStatus(
    val disrupted: Boolean,
    /** Line codes with a disruption, such as NSL. */
    val lines: List<String> = emptyList(),
    val message: String = "",
)

@Serializable
data class Album(val id: String, val name: String, val photos: List<String> = emptyList())

@Serializable
data class Watchlist(val id: String, val name: String, val symbols: List<String> = emptyList())

@Serializable
enum class ThemeMode(val label: String) {
    System("System"),
    Light("Light"),
    Dark("Dark");

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        System -> systemDark
        Light -> false
        Dark -> true
    }
}
