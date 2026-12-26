package com.thangkieu.purrlook.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * What a Google Drive backup holds: the choices you made, listed one by one, so a new field in
 * [AppState] stays out until it's added here. Left out on purpose: the LTA key, where the phone was,
 * prices and bus times (fetched again), and what belongs to this phone only, such as which widget
 * shows which album, the score on each tic-tac-toe widget (a new phone numbers its widgets afresh),
 * whether lunar events are copied to the phone's calendar (a new phone has to allow that first) and your
 * own covers, whose videos would make every backup many times bigger.
 */
@Serializable
data class Backup(
    val version: Int = VERSION,
    /** Which install made it, so two phones on one Google account don't quietly overwrite each other. */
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
) {
    /** The photo files the albums use. A name that isn't one Purr Widgets makes is ignored: it becomes a file path. */
    val photos: Set<String> get() = albums.flatMap { it.photos }.filter(::isPhotoName).toSet()

    /**
     * Puts the backup's choices over [now]. The LTA key, the widgets on this phone and the fetched data
     * stay. Photos that aren't in [have] are dropped from their albums.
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
    ).migrated()

    companion object {
        /** Raise this when an older version of Purr Widgets could no longer restore the backup correctly. */
        const val VERSION = 1

        private val photoName = Regex("[A-Za-z0-9-]{1,64}\\.jpg")
        fun isPhotoName(name: String) = photoName.matches(name)

        fun of(s: AppState, install: String, now: Long) = Backup(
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
        )
    }
}
