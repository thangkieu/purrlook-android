package com.thangkieu.purrlook.core

import kotlin.random.Random

/** What a pet asks you after you stroke it, like a friend at home would. Short, so it fits the smallest widget. */
object PetTalk {
    private val anytime = listOf("Are you okay?", "Missed me?", "Need a hug?", "Drinking water?")
    private val morning = listOf("Did you sleep well?", "Had breakfast?", "Big plans today?", "Ready for today?")
    private val afternoon = listOf("Eaten lunch yet?", "How's your day?", "Busy day today?", "Need a break?")
    private val evening = listOf("How was your day?", "Eaten dinner yet?", "What made you smile?", "Tired today?", "Time to relax?")
    private val night = listOf("Can't sleep?", "Still awake?", "Rest soon, okay?")

    /** What it may ask at this [hour] of the day. */
    fun at(hour: Int): List<String> = when {
        hour >= PetConfig.SLEEP_FROM || hour < PetConfig.SLEEP_UNTIL -> night
        hour < 12 -> morning + anytime
        hour < 18 -> afternoon + anytime
        else -> evening + anytime
    }

    val all: Set<String> = (0..23).flatMap(::at).toSet()

    /** One of them at random, but never the [last] one again. */
    fun pick(hour: Int, last: String?, random: Random): String = (at(hour) - setOfNotNull(last)).random(random)
}
