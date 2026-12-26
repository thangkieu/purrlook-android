package com.thangkieu.purrlook.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * What a Google Drive backup holds: the choices you made, listed one by one, so a new field in
 * [AppState] stays out until it's added here. Left out on purpose: the LTA key, where the phone was,
 * prices and bus times (fetched again), and what belongs to this phone only, such as which widget
 * shows which album, the score on each tic-tac-toe widget (a new phone numbers its widgets afresh) and
 * whether lunar events are copied to the phone's calendar (a new phone has to allow that first).
 */
@Serializable
data class Backup(
    val version: Int = VERSION,
    /** Which install made it, so each phone on one Google account keeps its own. */
    val install: String,
    /** When it was made, in milliseconds since 1970. */
    val madeAt: Long,
    val watchlists: List<Watchlist> = emptyList(),
    val names: Map<String, String> = emptyMap(),
    val themeMode: ThemeMode = ThemeMode.System,
    val places: List<Place> = emptyList(),
    val favBuses: List<String> = emptyList(),
    val albums: List<Album> = emptyList(),
    val slideAuto: Boolean = true,
    val shuffle: Boolean = false,
    val fill: Boolean = true,
    /** From the former pet widget, passed on untouched. Purr Pet imports these three fields, so never rename them. */
    val pets: JsonObject = JsonObject(emptyMap()),
    val gifts: JsonObject = JsonObject(emptyMap()),
    val treatYear: JsonObject = JsonObject(emptyMap()),
    val chaySet: ChaySet = ChaySet.Off,
    val chayDays: List<Int> = emptyList(),
    val chayEve: Boolean = true,
    val chayDay: Boolean = true,
    val lunarEvents: List<LunarEvent> = emptyList(),
    /** Your own covers, or null in a backup from before they were part of it, which leaves the phone's covers alone. */
    val covers: CoverSettings? = null,
    /** The ids of the covers that are videos. Each of those has a still picture too. */
    val coverVideos: List<String> = emptyList(),
) {
    /** The photo files the albums use. A name that isn't one Purr Widgets makes is ignored: it becomes a file path. */
    val photos: Set<String> get() = albums.flatMap { it.photos }.filter(::isPhotoName).toSet()

    /** The covers' files, as `covers/<id>.jpg` and, for a video, `covers/<id>.mp4` as well. */
    val coverFiles: Set<String> get() {
        val ids = covers?.list.orEmpty().map { it.id }.filter(Covers::isId).toSet()
        return ids.map(::coverStill).toSet() + coverVideos.filter { it in ids }.map(::coverVideo)
    }

    /** Every file that goes with this backup. */
    val files: Set<String> get() = photos + coverFiles

    /**
     * What's in it, to read before a restore, such as "2 watchlists (5 stocks), 1 place, 14 photos". Settings such as
     * the theme are always in it, so they aren't counted.
     */
    fun contents(): String {
        fun of(n: Int, one: String, many: String = one + "s") = if (n == 0) null else "$n ${if (n == 1) one else many}"
        val stocks = of(watchlists.flatMap { it.symbols }.distinct().size, "stock")
        val parts = listOfNotNull(
            of(watchlists.size, "watchlist")?.let { if (stocks == null) null else "$it ($stocks)" },
            of(places.size, "place"),
            of(favBuses.size, "favourite bus", "favourite buses"),
            of(photos.size, "photo"),
            of(covers?.list.orEmpty().size, "cover"),
            of(lunarEvents.size, "lunar event"),
            if (chaySet == ChaySet.Off) null else "vegetarian days",
            of(pets.size, "pet"),
        )
        return parts.joinToString(", ").ifEmpty { "only settings, no lists, places or photos" }
    }

    /** Nothing you added is in it, as on a phone where Purr Widgets has just been installed. */
    val isEmpty: Boolean get() =
        (watchlists == AppState().migrated().watchlists || watchlists.all { it.symbols.isEmpty() }) &&
            places.isEmpty() && favBuses.isEmpty() && photos.isEmpty() && covers?.list.isNullOrEmpty() &&
            lunarEvents.isEmpty() && chaySet == ChaySet.Off && pets.isEmpty() && gifts.isEmpty()

    /**
     * The same backup without what changes by itself, to tell whether there is anything new to back up. Covers that
     * take turns would otherwise make a new backup each week and push the older ones out.
     */
    fun settled(): Backup = copy(
        covers = covers?.let { it.copy(shownId = it.shownId.takeIf { id -> id == Covers.PAINTED }, changedAt = 0) },
    )

    /**
     * Puts the backup's choices over [now]. The LTA key, the widgets on this phone and the fetched data
     * stay. Photos and covers whose files aren't in [have] are left out.
     */
    fun over(now: AppState, have: Set<String>): AppState = now.copy(
        watchlists = watchlists,
        names = now.names + names,
        themeMode = themeMode,
        places = places,
        favBuses = favBuses,
        albums = albums.map { a -> a.copy(photos = a.photos.filter { it in have }) }.ifEmpty { now.albums },
        slideAuto = slideAuto,
        shuffle = shuffle,
        fill = fill,
        pets = pets,
        gifts = gifts,
        treatYear = treatYear,
        chaySet = chaySet,
        chayDays = chayDays,
        chayEve = chayEve,
        chayDay = chayDay,
        lunarEvents = lunarEvents,
        covers = covers?.let { c ->
            c.copy(
                list = c.list.filter { coverStill(it.id) in have }.distinctBy { it.id }.take(Covers.MAX),
                dim = c.dim.coerceIn(0f, 0.7f),
                blur = c.blur.coerceIn(0f, 1f),
            )
        } ?: now.covers,
    ).migrated()

    companion object {
        /** Raise this when an older version of Purr Widgets could no longer restore the backup correctly. */
        const val VERSION = 1

        private val photoName = Regex("[A-Za-z0-9-]{1,64}\\.jpg")
        fun isPhotoName(name: String) = photoName.matches(name)

        const val COVERS = "covers/"
        fun coverStill(id: String) = "$COVERS$id.jpg"
        fun coverVideo(id: String) = "$COVERS$id.mp4"

        fun of(s: AppState, install: String, now: Long, coverVideos: List<String> = emptyList()) = Backup(
            install = install,
            madeAt = now,
            watchlists = s.watchlists,
            names = s.names,
            themeMode = s.themeMode,
            places = s.places,
            favBuses = s.favBuses,
            albums = s.albums,
            slideAuto = s.slideAuto,
            shuffle = s.shuffle,
            fill = s.fill,
            pets = s.pets,
            gifts = s.gifts,
            treatYear = s.treatYear,
            chaySet = s.chaySet,
            chayDays = s.chayDays,
            chayEve = s.chayEve,
            chayDay = s.chayDay,
            lunarEvents = s.lunarEvents,
            covers = s.covers,
            coverVideos = coverVideos,
        )
    }
}
