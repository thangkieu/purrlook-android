package com.thangkieu.purrlook.core

import kotlin.random.Random

object Slides {
    fun order(photos: List<String>, shuffle: Boolean, seed: Long): List<String> = if (shuffle) photos.shuffled(Random(seed)) else photos

    /** The photos a widget takes turns through: each photo once, since the widget tells them apart by name. */
    fun forWidget(photos: List<String>, shuffle: Boolean, seed: Long): List<String> = order(photos.distinct(), shuffle, seed)

    /** The most a widget photo may take in memory. Android keeps only about 2 MB of a slider's photos at once,
     *  so a bigger photo pushes the others out and they never get shown. */
    const val MAX_PHOTO_BYTES = 480 * 1024

    /**
     * How big to draw a [srcW] x [srcH] photo in a [boxW] x [boxH] widget, in pixels.
     * Filling crops, so the photo must cover the box; fitting keeps all of it inside. Never bigger than the
     * photo itself, and never more than [maxBytes] at [bytesPerPixel].
     */
    fun fit(srcW: Int, srcH: Int, boxW: Int, boxH: Int, fill: Boolean, maxBytes: Int = MAX_PHOTO_BYTES, bytesPerPixel: Int = 2): Pair<Int, Int> {
        if (srcW <= 0 || srcH <= 0) return 0 to 0
        val bw = boxW.coerceAtLeast(1).toDouble()
        val bh = boxH.coerceAtLeast(1).toDouble()
        var scale = if (fill) maxOf(bw / srcW, bh / srcH) else minOf(bw / srcW, bh / srcH)
        scale = minOf(scale, 1.0)
        val bytes = srcW * scale * srcH * scale * bytesPerPixel
        if (bytes > maxBytes) scale *= kotlin.math.sqrt(maxBytes / bytes)
        val w = (srcW * scale).toInt().coerceAtLeast(1)
        val h = (srcH * scale).toInt().coerceAtLeast(1)
        return w to h
    }

    /** Page dots: how many to show and which one is lit. A long album shows a window of [max] dots that moves with you. */
    data class Dots(val shown: Int, val lit: Int)

    fun dots(position: Int, count: Int, max: Int = 7): Dots {
        if (count <= 0) return Dots(0, 0)
        val p = position.coerceIn(0, count - 1)
        if (count <= max) return Dots(count, p)
        val start = (p - max / 2).coerceIn(0, count - max)
        return Dots(max, p - start)
    }

    /** The photo after [shown] in a widget of [count] photos, back to the first after the last. */
    fun nextIndex(shown: Int, count: Int): Int = if (count <= 0) 0 else (shown.coerceAtLeast(0) + 1) % count
}
