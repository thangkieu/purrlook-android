package com.thangkieu.purrlook.core

import kotlin.random.Random

object Slides {
    /** Photos in the order the widget shows them: as added, or shuffled the same way until the seed changes. */
    fun order(photos: List<String>, shuffle: Boolean, seed: Long): List<String> =
        if (shuffle) photos.shuffled(Random(seed)) else photos

    fun caption(position: Int, count: Int, album: String): String = "${position + 1} of $count · Album: $album"
}
