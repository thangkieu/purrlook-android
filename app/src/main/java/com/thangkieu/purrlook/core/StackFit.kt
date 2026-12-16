package com.thangkieu.purrlook.core

/**
 * Android's StackView draws its front card at 90% of its own size, pushed down by a tenth of its
 * height, inside a 4dp frame. That leaves an empty band around the card on the home screen.
 * These margins grow the stack past the widget's edges, so the front card covers the whole widget
 * and the widget's own frame cuts off the rest.
 */
object StackFit {
    data class Margins(val left: Float, val top: Float, val right: Float, val bottom: Float)

    private const val SHIFT = 0.1f // StackView's PERSPECTIVE_SHIFT_FACTOR_X and _Y
    private const val FRAME = 4f // StackView's FRAME_PADDING, in dp

    /** [width] and [height] are the widget's size in dp. [bleed] lets the card run a little past each edge, to hide rounding. */
    fun margins(width: Float, height: Float, bleed: Float = 1f): Margins {
        val w = width + 2 * bleed
        val h = height + 2 * bleed
        val stackW = (w + 2 * FRAME) / (1 - SHIFT)
        val stackH = (h + 2 * FRAME) / (1 - SHIFT)
        val left = -FRAME - bleed
        val top = -(SHIFT * stackH + FRAME) - bleed
        return Margins(
            left = left,
            top = top,
            right = width - (left + stackW),
            bottom = height - (top + stackH),
        )
    }
}
