package com.thangkieu.purrlook.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Everything Purr Widgets keeps: your choices plus the last prices and arrivals it fetched. */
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

    /** Where the phone was the last time you tapped ↻ on a Near me widget. Read only on that tap. */
    val nearLat: Double = 0.0,
    val nearLon: Double = 0.0,
    val nearAt: Long = 0,
    /** The stops closest to that spot, and which tap they were found for. */
    val nearStops: List<Stop> = emptyList(),
    val nearFoundFor: Long = 0,
    /** A short line for the Near me widget while it looks for you, or why it couldn't. */
    val nearNote: String? = null,

    val albums: List<Album> = listOf(Album(id = "fav", name = "Favourites")),
    val slideAuto: Boolean = true,
    val shuffle: Boolean = false,
    val fill: Boolean = true,

    /** Which album or place each widget on the home screen shows, by widget id. */
    val widgetAlbum: Map<Int, String> = emptyMap(),
    val widgetPlace: Map<Int, String> = emptyMap(),
    /** How each widget looks, by widget id, set on the widget's setup screen. Missing means the app-wide defaults. */
    val widgetStyle: Map<Int, WidgetStyle> = emptyMap(),

    /** Favourite bus numbers, in the order you starred them. A favourite counts at every stop. */
    val favBuses: List<String> = emptyList(),
    /** The bus row you tapped on each bus widget, as stop code|bus number. Tap again to clear. */
    val busMark: Map<Int, String> = emptyMap(),

    /** The game and score on each tic-tac-toe widget, by widget id. */
    val games: Map<Int, TicTacToe> = emptyMap(),

    /**
     * The pets, gifts and holiday treats of the pet widget, which now lives in its own app, Purr Pet. Purr Widgets
     * only keeps them as they were saved, so a backup file can still carry them there.
     */
    val pets: JsonObject = JsonObject(emptyMap()),
    val gifts: JsonObject = JsonObject(emptyMap()),
    val treatYear: JsonObject = JsonObject(emptyMap()),

    /** Lịch âm shows events from the phone's calendars. Off until you turn it on in the widget's setup. */
    val phoneEvents: Boolean = false,
    /** Phone calendars you unticked, by calendar id. */
    val hiddenCalendars: List<Long> = emptyList(),

    /** Which days of the lunar month you eat vegetarian, set on the Lịch âm tab. */
    val chaySet: ChaySet = ChaySet.Off,
    /** Your own days, for [ChaySet.Custom]. */
    val chayDays: List<Int> = emptyList(),
    /** A reminder at 8 PM the evening before, and at 8 AM on the day. */
    val chayEve: Boolean = true,
    val chayDay: Boolean = true,
    /** Days of the lunar calendar you added, such as a giỗ, with their own reminders. */
    val lunarEvents: List<LunarEvent> = emptyList(),
    /** Copies [lunarEvents] into the phone's calendar. Off until you turn it on in Settings; each phone has its own choice. */
    val lunarToCalendar: Boolean = false,

    /** Your own covers for the top of each tab, in the order you added them. The pictures are files on this phone. */
    val covers: List<CoverRef> = emptyList(),
    /** The one on show, or [Covers.PAINTED] for the painted cat while keeping your own. */
    val coverId: String? = null,
    val coverChange: CoverChange = CoverChange.Day,
    val coverChangedAt: Long = 0,

    /** The last weather fetched from NEA, for the weather widget. */
    val weather: Weather = Weather(),
    val weatherError: String? = null,
    /** A short line for a Near me weather widget while it looks for you, or why it couldn't. */
    val weatherNote: String? = null,
    /** Which area each weather widget shows: an NEA area name, [NEAR_ME], or "place:" and a saved place's id. */
    val widgetArea: Map<Int, String> = emptyMap(),

    /** When ↻ was tapped, by "stocks", "buses" or "weather", while that refresh runs. The widgets show a spinner meanwhile. */
    val refreshing: Map<String, Long> = emptyMap(),
) {
    /** True while a refresh of [key] that you started with ↻ is still running, for up to a minute. */
    fun busy(key: String, now: Long = System.currentTimeMillis()): Boolean =
        refreshing[key]?.let { now - it in 0 until 60_000 } == true

    /** What the photo widgets show. When none of it changed, they're left alone, so the photo on show stays put. */
    fun photoLook(): List<Any?> = listOf(albums, slideAuto, shuffle, fill, widgetAlbum, widgetStyle, themeMode)

    /** Your cover on show, or null for the painted cat. */
    val cover: CoverRef? get() = if (coverId == Covers.PAINTED) null else covers.firstOrNull { it.id == coverId } ?: covers.firstOrNull()

    /** Adds covers and shows the first of them. */
    fun withCovers(added: List<CoverRef>, now: Long): AppState =
        if (added.isEmpty()) this else copy(covers = covers + added, coverId = added.first().id, coverChangedAt = now)

    fun showingCover(id: String, now: Long): AppState = copy(coverId = id, coverChangedAt = now)

    fun placingCover(ref: CoverRef): AppState = copy(covers = covers.map { if (it.id == ref.id) ref else it })

    /** Removing the cover on show moves on to the one after it. */
    fun withoutCover(id: String): AppState {
        val left = covers.filter { it.id != id }
        val shown = if (cover?.id == id) Covers.next(covers, id)?.id?.takeIf { it != id } else coverId
        return copy(covers = left, coverId = if (left.isEmpty()) null else shown)
    }

    /** Moves on to your next cover when it's time to. The painted cat stays until you pick something else. */
    fun nextCoverIfDue(now: Long, opened: Boolean): AppState {
        val shown = cover
        if (shown == null || covers.size < 2 || !Covers.isDue(coverChange, coverChangedAt, now, opened)) return this
        return copy(coverId = Covers.next(covers, shown.id)?.id, coverChangedAt = now)
    }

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

    /** The Near me widget's place: the stops closest to where you last tapped ↻. */
    val nearPlace: Place get() = Place(id = NEAR_ME, name = "Near me", stops = nearStops)

    fun placeFor(widgetId: Int): Place? =
        if (widgetPlace[widgetId] == NEAR_ME) nearPlace else widgetPlace[widgetId]?.let { id -> places.firstOrNull { it.id == id } } ?: places.firstOrNull()

    fun albumFor(widgetId: Int): Album? =
        widgetAlbum[widgetId]?.let { id -> albums.firstOrNull { it.id == id } } ?: albums.firstOrNull()

    fun styleFor(widgetId: Int): WidgetStyle = widgetStyle[widgetId] ?: WidgetStyle()

    /** Light, Dark or the phone's setting for one widget; the app's theme until you pick one for it. */
    fun lookFor(widgetId: Int): ThemeMode = styleFor(widgetId).look ?: themeMode
    fun backdropFor(widgetId: Int): Backdrop = styleFor(widgetId).backdrop
    fun fillFor(widgetId: Int): Boolean = styleFor(widgetId).fill ?: fill
    fun autoFor(widgetId: Int): Boolean = styleFor(widgetId).auto ?: slideAuto
    fun shuffleFor(widgetId: Int): Boolean = styleFor(widgetId).shuffle ?: shuffle

    fun gameFor(widgetId: Int): TicTacToe = games[widgetId] ?: TicTacToe()
    fun withGame(widgetId: Int, change: (TicTacToe) -> TicTacToe): AppState =
        copy(games = games + (widgetId to change(gameFor(widgetId))))

    /** Forgets everything kept for widgets you removed from the home screen. */
    fun withoutWidgets(ids: Collection<Int>): AppState = copy(
        widgetAlbum = widgetAlbum - ids.toSet(),
        widgetPlace = widgetPlace - ids.toSet(),
        widgetStyle = widgetStyle - ids.toSet(),
        busMark = busMark - ids.toSet(),
        games = games - ids.toSet(),
        widgetArea = widgetArea - ids.toSet(),
    )

    /**
     * Where a weather widget looks: its name, a short line under it, and the point it stands for.
     * Null for Near me before you first tapped ↻.
     */
    fun weatherSpot(widgetId: Int): WeatherSpot? {
        val pick = widgetArea[widgetId] ?: NEAR_ME
        return when {
            pick == NEAR_ME -> if (nearAt == 0L) null else {
                val area = weather.nearestArea(nearLat, nearLon)
                WeatherSpot(area?.name ?: "Near me", "Near me", nearLat, nearLon, area?.name)
            }
            pick.startsWith(PLACE) -> {
                val place = places.firstOrNull { it.id == pick.removePrefix(PLACE) }
                val stop = place?.stops?.firstOrNull { it.lat != 0.0 || it.lon != 0.0 }
                if (place == null || stop == null) null else {
                    val area = weather.nearestArea(stop.lat, stop.lon)
                    WeatherSpot(listOfNotNull(place.name, area?.name).joinToString(" · "), "Your place", stop.lat, stop.lon, area?.name)
                }
            }
            else -> {
                val area = weather.area(pick)
                WeatherSpot(pick, "Your area", area?.lat ?: 1.3521, area?.lon ?: 103.8198, pick)
            }
        }
    }

    companion object {
        /** The widget setting for "the stops near me" in place of a saved place. */
        const val NEAR_ME = "near"
        /** A weather widget following one of your saved places. */
        const val PLACE = "place:"
    }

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
    /** Bus type for each arrival, in the same order: SD single deck, DD double deck, BD bendy. */
    val types: List<String> = emptyList(),
) {
    /** The type of the next bus still on show: DD for a double decker, or "" if LTA didn't say. */
    fun nextType(now: Long): String {
        val i = arrivals.indexOfFirst { it > now - 60_000 }
        return if (i < 0) "" else types.getOrNull(i).orEmpty()
    }
}

@Serializable
data class LineStatus(
    val disrupted: Boolean,
    /** Line codes with a disruption, such as NSL. */
    val lines: List<String> = emptyList(),
    val message: String = "",
)

/** A weather widget's spot: [area] is the NEA town area used for the 2-hour forecast. */
data class WeatherSpot(val title: String, val sub: String, val lat: Double, val lon: Double, val area: String?)

/** One widget's own look. A null value follows the app-wide setting. */
@Serializable
data class WidgetStyle(
    val look: ThemeMode? = null,
    /** The card lets the wallpaper show through a little. */
    val seeThrough: Boolean = false,
    /** The card is almost solid, like frosted glass. Ignored when seeThrough is on. */
    val frosted: Boolean = false,
    /** Photo widgets: fill the widget (crop) or show the whole photo. */
    val fill: Boolean? = null,
    /** Photo widgets: next photo every 12 seconds, or only on tap. */
    val auto: Boolean? = null,
    /** Photo widgets: shuffled, or in the order you added them. */
    val shuffle: Boolean? = null,
)

/** A widget card's background: solid, frosted (almost solid) or see-through. */
enum class Backdrop { Solid, Frosted, SeeThrough }

val WidgetStyle.backdrop: Backdrop
    get() = when {
        seeThrough -> Backdrop.SeeThrough
        frosted -> Backdrop.Frosted
        else -> Backdrop.Solid
    }

fun WidgetStyle.withBackdrop(b: Backdrop) = copy(seeThrough = b == Backdrop.SeeThrough, frosted = b == Backdrop.Frosted)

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
