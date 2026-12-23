package com.thangkieu.purrlook.core

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId

/** Cat or dog. You can have one of each. */
@Serializable
enum class Species(val label: String) { Cat("Cat"), Dog("Dog") }

@Serializable
enum class Stage(val label: String) { Baby("Baby"), Young("Young"), Adult("Adult") }

/** Which picture shows. The names match the sprite files: cat_baby_hungry and so on. */
enum class Mood { Neutral, Happy, Hungry, Sad, Sleeping, Eating, Playing, Dirty }

/** The three buttons. */
@Serializable
enum class Care(val label: String) { Feed("Feed"), Play("Play"), Clean("Clean") }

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
    /** Clean sets clean to this. */
    const val CLEAN_TO = 100.0

    const val HUNGRY_BELOW = 40.0
    const val DIRTY_BELOW = 30.0
    const val SAD_BELOW = 30.0
    const val HAPPY_FROM = 70.0

    /** Asleep from 22:00 until 07:00, phone time. */
    const val SLEEP_FROM = 22
    const val SLEEP_UNTIL = 7

    /** How long the eating, playing or happy picture shows after a tap. */
    const val JUST_TAPPED_MS = 3_000L

    /** Care days to grow up. */
    const val YOUNG_AT = 3
    const val ADULT_AT = 14
}

/**
 * Your cat or dog. The needs are as they were at [savedAt]; [at] works out what they are now, since
 * Purrlook runs no timer. It never changes in place: each step gives back a new pet.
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
    /** The last button tapped, and when, for the eating, playing or happy picture just after. */
    val lastCare: Care? = null,
    val lastCareAt: Long = 0,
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

    /** A tap on one of the buttons at [now]. It also counts towards today's care day. */
    fun care(what: Care, now: Long, zone: ZoneId): Pet {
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
        return cared.copy(
            day = today,
            fedOnDay = fed,
            playedOrCleanedOnDay = other,
            dayCounted = counted || counts,
            careDays = cared.careDays + if (counts) 1 else 0,
            lastCare = what,
            lastCareAt = now,
        )
    }

    /** The button tapped in the last few seconds before [now], or null once its picture is over. */
    fun justTapped(now: Long): Care? = lastCare.takeIf { now - lastCareAt in 0 until PetConfig.JUST_TAPPED_MS }

    /** Which picture shows at [now]: the first rule that fits. */
    fun mood(now: Long, zone: ZoneId): Mood {
        val p = at(now)
        val c = config
        return when (justTapped(now)) {
            Care.Feed -> Mood.Eating
            Care.Play -> Mood.Playing
            Care.Clean -> Mood.Happy
            null -> when {
                asleep(now, zone) -> Mood.Sleeping
                p.food < c.HUNGRY_BELOW -> Mood.Hungry
                p.clean < c.DIRTY_BELOW -> Mood.Dirty
                p.fun_ < c.SAD_BELOW -> Mood.Sad
                p.food >= c.HAPPY_FROM && p.fun_ >= c.HAPPY_FROM && p.clean >= c.HAPPY_FROM -> Mood.Happy
                else -> Mood.Neutral
            }
        }
    }

    /** The button for the lowest need at [now]; food first when two are level. */
    fun mostNeeded(now: Long): Care {
        val p = at(now)
        return listOf(Care.Feed to p.food, Care.Play to p.fun_, Care.Clean to p.clean).minBy { it.second }.first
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
