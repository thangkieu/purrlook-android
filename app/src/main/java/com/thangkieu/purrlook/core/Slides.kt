package com.thangkieu.purrlook.core

import kotlin.random.Random

object Slides {
    fun order(photos: List<String>, shuffle: Boolean, seed: Long): List<String> = if (shuffle) photos.shuffled(Random(seed)) else photos

    /** Page dots: how many to show and which one is lit. A long album shows a window of [max] dots that moves with you. */
    data class Dots(val shown: Int, val lit: Int)

    fun dots(position: Int, count: Int, max: Int = 7): Dots {
        if (count <= 0) return Dots(0, 0)
        val p = position.coerceIn(0, count - 1)
        if (count <= max) return Dots(count, p)
        val start = (p - max / 2).coerceIn(0, count - max)
        return Dots(max, p - start)
    }
}
