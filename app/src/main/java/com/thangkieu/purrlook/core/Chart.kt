package com.thangkieu.purrlook.core

/** Where a day's price line sits inside a box, for the widget and in-app charts. Pure maths, easy to test. */
object Chart {
    /** Keeps at most [max] points, evenly spread, always keeping the first and last. */
    fun thin(points: List<Double>, max: Int): List<Double> {
        if (points.size <= max || max < 2) return points
        val step = (points.size - 1).toDouble() / (max - 1)
        return List(max) { i -> points[Math.round(i * step).toInt().coerceAtMost(points.size - 1)] }
    }

    data class Plot(
        /** x and y pairs, in the box's own units, top-left is 0,0. */
        val xs: List<Float>,
        val ys: List<Float>,
        /** Where yesterday's close sits, or null when it's unknown. */
        val baseY: Float?,
        /** 1 when the last price is above yesterday's close (or the first point), -1 below, 0 flat. */
        val direction: Int,
    )

    /**
     * Lays [points] out across a box [w] wide and [h] tall with [pad] spare at top and bottom.
     * The range always includes yesterday's close, so the dashed line stays on the chart.
     * Returns null when there are fewer than two points.
     */
    fun plot(points: List<Double>, previousClose: Double?, w: Float, h: Float, pad: Float = 0f): Plot? {
        if (points.size < 2 || w <= 0f || h <= 0f) return null
        var lo = points.min()
        var hi = points.max()
        if (previousClose != null && previousClose > 0) {
            lo = minOf(lo, previousClose)
            hi = maxOf(hi, previousClose)
        }
        if (hi - lo < 1e-9) { hi += 0.5; lo -= 0.5 }
        val inner = (h - 2 * pad).coerceAtLeast(1f)
        fun y(v: Double) = (pad + (hi - v) / (hi - lo) * inner).toFloat()
        val xs = points.indices.map { it * w / (points.size - 1) }
        val ys = points.map { y(it) }
        val ref = previousClose?.takeIf { it > 0 } ?: points.first()
        val last = points.last()
        val dir = when {
            last > ref -> 1
            last < ref -> -1
            else -> 0
        }
        return Plot(xs, ys, previousClose?.takeIf { it > 0 }?.let { y(it) }, dir)
    }
}
