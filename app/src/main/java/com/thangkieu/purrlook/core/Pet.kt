package com.thangkieu.purrlook.core

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

/**
 * The kinds of pet, and all that sets one apart besides its drawings. You can have one of each. They are saved by
 * name, and the names are also in the names of the picture files (pet_cat_baby_happy), so never rename or remove one.
 */
@Serializable
enum class Species(val label: String, val home: Home, val chases: Chase, val hidesIn: HidingPlace) {
    Cat("Cat", Home.Room, Chase.Butterfly, HidingPlace.Box),
    Dog("Dog", Home.Room, Chase.Butterfly, HidingPlace.Box),
    Marimo("Marimo", Home.Bowl, Chase.Bubble, HidingPlace.Cup),
    Fish("Fish", Home.Bowl, Chase.Bubble, HidingPlace.Pot),
}

/** Where a pet lives: on the rug in the room, or in something of its own that stands there. */
enum class Home { Room, Bowl }

/** What a pet runs after when you play with it. */
enum class Chase { Butterfly, Bubble }

/** What a pet hides in for hide and seek, and the [word] for it. Its own Box move has it popping out of the same thing. */
enum class HidingPlace(val word: String) { Box("box"), Cup("cup"), Pot("pot") }

@Serializable
enum class Stage(val label: String) { Baby("Baby"), Young("Young"), Adult("Adult") }

/** Which picture shows. The names match the sprite files: cat_baby_hungry and so on. */
enum class Mood { Neutral, Happy, Hungry, Sad, Sleeping, Eating, Playing, Dirty }

/** The three buttons. */
@Serializable
enum class Care(val label: String) { Feed("Feed"), Play("Play"), Clean("Clean") }

/**
 * What the pet does just after a tap, and the picture it has then. Each button has more than one move, so
 * you don't know which you'll get. The last three are for a tap on the pet itself.
 */
@Serializable
enum class PetMove(val care: Care?, val mood: Mood) {
    Eat(Care.Feed, Mood.Eating), Snack(Care.Feed, Mood.Eating),
    Run(Care.Play, Mood.Playing), Yarn(Care.Play, Mood.Playing), Box(Care.Play, Mood.Playing),
    Shake(Care.Clean, Mood.Happy), Bath(Care.Clean, Mood.Happy),
    Stroke(null, Mood.Happy), Heart(null, Mood.Happy), Stretch(null, Mood.Happy), Grumble(null, Mood.Sleeping),
}

/**
 * A game of hide and seek: the pet is in one of [PetConfig.PLACES] boxes since [since], and you have [looked] in
 * some. Once it's [found] it pops out of the one it was in.
 */
@Serializable
data class Hiding(val place: Int, val since: Long, val looked: Set<Int> = emptySet(), val found: Boolean = false)

/** Every number that sets how the pet behaves, in one place so it's easy to tune. */
object PetConfig {
    const val START = 80.0
    const val MIN = 0.0
    const val MAX = 100.0

    /** How much each need drops per hour. */
    const val FOOD_PER_HOUR = 4.0
    const val FUN_PER_HOUR = 3.0
    const val CLEAN_PER_HOUR = 2.0

    const val FEED = 40.0
    const val PLAY = 35.0
    /** A little fun for a tap on the pet itself. */
    const val STROKE = 5.0
    /** Clean sets clean to this. */
    const val CLEAN_TO = 100.0

    const val HUNGRY_BELOW = 40.0
    const val DIRTY_BELOW = 30.0
    const val SAD_BELOW = 30.0
    const val HAPPY_FROM = 70.0

    /** Asleep from 22:00 until 07:00, phone time. */
    const val SLEEP_FROM = 22
    const val SLEEP_UNTIL = 7

    /** A nap after lunch, unless it needs something. */
    const val NAP_FROM = 14
    const val NAP_UNTIL = 15

    /** The first stroke of the day before this hour gets a morning stretch. */
    const val MORNING_UNTIL = 12

    /** At most this many gifts pile up while you're away. */
    const val MOST_GIFTS = 3

    /** How long the eating, playing or happy picture shows after a tap. */
    const val JUST_TAPPED_MS = 3_000L

    /** How long the pet's question stays up after a stroke. The work after a tap has to end within 10 seconds. */
    const val TALK_MS = 7_000L

    /** Hide and seek: how many boxes, and how long until the pet comes out by itself. */
    const val PLACES = 3
    const val HIDE_MS = 10 * 60_000L

    /** Care days to grow up. */
    const val YOUNG_AT = 3
    const val ADULT_AT = 14
}

/**
 * One of your pets. The needs are as they were at [savedAt]; [at] works out what they are now, since
 * Purr Widgets runs no timer. It never changes in place: each step gives back a new pet.
 */
@Serializable
data class Pet(
    val species: Species,
    val name: String,
    val food: Double = PetConfig.START,
    val fun_: Double = PetConfig.START,
    val clean: Double = PetConfig.START,
    /** When the needs above were worked out, in milliseconds since 1970. */
    val savedAt: Long = 0,
    /** Calendar days with a Feed and also a Play or Clean. Never goes down. */
    val careDays: Int = 0,
    /** The day the flags below are for, as yyyy-mm-dd in phone time. */
    val day: String = "",
    val fedOnDay: Boolean = false,
    val playedOrCleanedOnDay: Boolean = false,
    val dayCounted: Boolean = false,
    /** What it did on the last tap, and when, for the move just after. */
    val lastMove: PetMove? = null,
    val lastMoveAt: Long = 0,
    /** The gift the last tap picked up, or null if the last tap was something else. */
    val lastGift: Gift? = null,
    /** The last day you stroked it, as yyyy-mm-dd. */
    val strokedOn: String = "",
    /** What it asked at the last stroke. [asks] says if it's still up. */
    val asked: String? = null,
    /** Care days that still owe you a gift, oldest first. Each is ready the morning after. */
    val goodDays: List<String> = emptyList(),
    /** The last game of hide and seek, until the next tap on anything else. [hidingAt] says if it's still on. */
    val hiding: Hiding? = null,
    /** For testing only: the room it has on any day, or null to go by the date. */
    val testRoom: Festival? = null,
) {
    val stage: Stage
        get() = when {
            careDays >= PetConfig.ADULT_AT -> Stage.Adult
            careDays >= PetConfig.YOUNG_AT -> Stage.Young
            else -> Stage.Baby
        }

    /** Care days still needed to reach the next stage, or null once adult. */
    val toNextStage: Int?
        get() = when (stage) {
            Stage.Baby -> PetConfig.YOUNG_AT - careDays
            Stage.Young -> PetConfig.ADULT_AT - careDays
            Stage.Adult -> null
        }

    /** How far it is through this stage, from 0 to 1, or null once adult. */
    val grown: Float?
        get() = when (stage) {
            Stage.Baby -> careDays / PetConfig.YOUNG_AT.toFloat()
            Stage.Young -> (careDays - PetConfig.YOUNG_AT) / (PetConfig.ADULT_AT - PetConfig.YOUNG_AT).toFloat()
            Stage.Adult -> null
        }

    /** The needs as they are at [now]. If the clock went back, no time has passed. */
    fun at(now: Long): Pet {
        if (savedAt == 0L) return copy(savedAt = now)
        val hours = (now - savedAt).coerceAtLeast(0) / 3_600_000.0
        return copy(
            food = clamp(food - PetConfig.FOOD_PER_HOUR * hours),
            fun_ = clamp(fun_ - PetConfig.FUN_PER_HOUR * hours),
            clean = clamp(clean - PetConfig.CLEAN_PER_HOUR * hours),
            savedAt = now,
        )
    }

    /** A baby again, as on its first day. Only the name stays; the gift album isn't the pet's own, so it stays too. */
    fun startOver(now: Long): Pet = Pet(species, name, savedAt = now)

    /**
     * A tap on one of the buttons at [now]. It also counts towards today's care day. Where the widget [canHide] it,
     * Play may start a game of hide and seek instead of a move.
     */
    fun care(what: Care, now: Long, zone: ZoneId, random: Random = Random.Default, canHide: Boolean = false): Pet {
        val p = at(now)
        val cared = when (what) {
            Care.Feed -> p.copy(food = clamp(p.food + PetConfig.FEED))
            Care.Play -> p.copy(fun_ = clamp(p.fun_ + PetConfig.PLAY))
            Care.Clean -> p.copy(clean = PetConfig.CLEAN_TO)
        }
        val today = dateOf(now, zone)
        val sameDay = cared.day == today
        val fed = (sameDay && cared.fedOnDay) || what == Care.Feed
        val other = (sameDay && cared.playedOrCleanedOnDay) || what != Care.Feed
        val counted = sameDay && cared.dayCounted
        val counts = fed && other && !counted
        // Never the same move twice in a row.
        val moves = PetMove.entries.filter { it.care == what && it != lastMove }
        // Hiding is as likely as any of the moves. Not twice in a row, nor after the box, which is how a game ends.
        val hides = canHide && what == Care.Play && hiding == null && lastMove != PetMove.Box && !asleep(now, zone)
        val pick = random.nextInt(moves.size + if (hides) 1 else 0)
        val done = cared.copy(
            day = today,
            fedOnDay = fed,
            playedOrCleanedOnDay = other,
            dayCounted = counted || counts,
            careDays = cared.careDays + if (counts) 1 else 0,
            goodDays = if (counts) (cared.goodDays + today).takeLast(PetConfig.MOST_GIFTS) else cared.goodDays,
            lastMove = moves.getOrNull(pick),
            lastMoveAt = now,
            lastGift = null,
            hiding = null,
        )
        return if (pick < moves.size) done else done.hide(now, random)
    }

    /** Starts a game of hide and seek at [now]. */
    fun hide(now: Long, random: Random = Random.Default): Pet =
        copy(hiding = Hiding(random.nextInt(PetConfig.PLACES), now), lastMove = null, lastMoveAt = now, lastGift = null)

    /** A look in one of the boxes. The pet pops out if it's in there. Nothing happens once the game is over. */
    fun seek(place: Int, now: Long, zone: ZoneId): Pet {
        val game = hidingAt(now, zone)?.takeIf { !it.found } ?: return this
        val opened = game.copy(looked = game.looked + place)
        if (place != game.place) return copy(hiding = opened)
        val p = at(now)
        return p.copy(fun_ = clamp(p.fun_ + PetConfig.STROKE), hiding = opened.copy(found = true), lastMove = PetMove.Box, lastMoveAt = now)
    }

    /** The game of hide and seek on show at [now]: until the pet has popped out, or came out by itself, or it's bedtime. */
    fun hidingAt(now: Long, zone: ZoneId): Hiding? = hiding?.takeIf {
        if (it.found) justMoved(now) == PetMove.Box else now - it.since in 0 until PetConfig.HIDE_MS && !asleep(now, zone)
    }

    /** A tap on the pet itself. It rolls over or smiles with a heart, stretches first thing in the morning, and grumbles if you wake it at night. Then it asks how you are. */
    fun stroke(now: Long, zone: ZoneId, random: Random = Random.Default): Pet {
        val p = at(now)
        val hour = Instant.ofEpochMilli(now).atZone(zone).hour
        if (asleep(now, zone)) {
            return p.copy(lastMove = PetMove.Grumble, lastMoveAt = now, lastGift = null, hiding = null, asked = PetTalk.pick(hour, asked, random))
        }
        val today = dateOf(now, zone)
        return p.copy(
            fun_ = clamp(p.fun_ + PetConfig.STROKE),
            strokedOn = today,
            lastMove = when {
                hour < PetConfig.MORNING_UNTIL && strokedOn != today -> PetMove.Stretch
                random.nextBoolean() -> PetMove.Heart
                else -> PetMove.Stroke
            },
            asked = PetTalk.pick(hour, asked, random),
            lastMoveAt = now,
            lastGift = null,
            hiding = null,
        )
    }

    /** The move a tap started in the last few seconds before [now], or null once it's over. */
    fun justMoved(now: Long): PetMove? = lastMove.takeIf { now - lastMoveAt in 0 until PetConfig.JUST_TAPPED_MS }

    /** The gift picked up in the last few seconds before [now]. */
    fun justFound(now: Long): Gift? = lastGift.takeIf { justMoved(now) != null }

    /** What the pet is asking at [now], for a moment after a stroke. A tap on anything else ends it. */
    fun asks(now: Long): String? = asked.takeIf { lastMove != null && lastMove.care == null && lastGift == null && now - lastMoveAt in 0 until PetConfig.TALK_MS }

    /** Asleep after lunch. A pet that needs something stays up. */
    fun napping(now: Long, zone: ZoneId): Boolean {
        val p = at(now)
        return Care.entries.none(p::low) && Instant.ofEpochMilli(now).atZone(zone).hour in PetConfig.NAP_FROM until PetConfig.NAP_UNTIL
    }

    /** Which picture shows at [now]: the first rule that fits. */
    fun mood(now: Long, zone: ZoneId): Mood {
        val p = at(now)
        val c = config
        return justMoved(now)?.mood ?: when {
            asleep(now, zone) -> Mood.Sleeping
            p.food < c.HUNGRY_BELOW -> Mood.Hungry
            p.clean < c.DIRTY_BELOW -> Mood.Dirty
            p.fun_ < c.SAD_BELOW -> Mood.Sad
            napping(now, zone) -> Mood.Sleeping
            p.food >= c.HAPPY_FROM && p.fun_ >= c.HAPPY_FROM && p.clean >= c.HAPPY_FROM -> Mood.Happy
            else -> Mood.Neutral
        }
    }

    /** How full the need behind a button was at [savedAt], from 0 to 100. */
    fun level(what: Care): Double = when (what) {
        Care.Feed -> food
        Care.Play -> fun_
        Care.Clean -> clean
    }

    /** Whether that need is low enough for the pet to look hungry, sad or dirty. */
    fun low(what: Care): Boolean = level(what) < when (what) {
        Care.Feed -> PetConfig.HUNGRY_BELOW
        Care.Play -> PetConfig.SAD_BELOW
        Care.Clean -> PetConfig.DIRTY_BELOW
    }

    /** The button for the lowest need at [now]; food first when two are level. */
    fun mostNeeded(now: Long): Care {
        val p = at(now)
        return Care.entries.minBy(p::level)
    }

    private val config get() = PetConfig

    companion object {
        fun asleep(now: Long, zone: ZoneId): Boolean {
            val h = Instant.ofEpochMilli(now).atZone(zone).hour
            return h >= PetConfig.SLEEP_FROM || h < PetConfig.SLEEP_UNTIL
        }

        fun dateOf(now: Long, zone: ZoneId): String = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString()

        private fun clamp(v: Double) = v.coerceIn(PetConfig.MIN, PetConfig.MAX)
    }
}
