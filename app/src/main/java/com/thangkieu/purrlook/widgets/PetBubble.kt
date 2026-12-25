package com.thangkieu.purrlook.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.core.content.res.ResourcesCompat
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.Home
import com.thangkieu.purrlook.core.Pet
import com.thangkieu.purrlook.core.Stage

/** What the bubble over a gift says. The first line is a treat, the second what to do. */
internal val GIFT_WORDS = listOf("For you!", "Tap me")

/** Which words a bubble takes the place of. */
internal enum class Hides { Nothing, Line, Name }

/** Where a bubble's tail ends, in dp on the widget. */
internal data class Tip(val x: Float, val y: Float)

/** A chat bubble: its [lines] at [textSize] dp in the [body], the [tail]'s tip, and where the [pet] steps back to. */
internal data class Bubble(
    val lines: List<String>,
    val textSize: Float,
    val body: Spot,
    val tail: Tip?,
    val pet: Spot,
    val hides: Hides = Hides.Nothing,
) {
    /** The body, its tail and its shadow. */
    val whole: Spot
        get() {
            val left = minOf(body.x, tail?.x ?: body.x) - EDGE
            val right = maxOf(body.right, tail?.x ?: body.right) + EDGE
            val bottom = maxOf(body.bottom + SHADOW, tail?.y ?: 0f) + EDGE
            return Spot(left, body.y - EDGE, right - left, bottom - body.y + EDGE)
        }

    companion object {
        /** Half the outline, and a little for its soft edge. */
        const val EDGE = 1.6f
        const val SHADOW = 2f
    }
}

/** Where a pet's eyes and mouth are in its picture, and how far down its head starts, from 0 to 1. The same for every mood. */
internal data class Face(val head: Float, val right: Float, val top: Float, val bottom: Float)

internal val Pet.face: Face
    get() = when {
        species.home == Home.Bowl -> Face(head = 0.18f, right = 0.6f, top = 0.48f, bottom = 0.78f)
        stage == Stage.Baby -> Face(head = 0.16f, right = 0.66f, top = 0.42f, bottom = 0.76f)
        stage == Stage.Young -> Face(head = 0.1f, right = 0.64f, top = 0.34f, bottom = 0.68f)
        else -> Face(head = 0.04f, right = 0.52f, top = 0.14f, bottom = 0.42f)
    }

private const val TAIL = 9f
private const val SIDES = 22f
private const val TEXT = 13f
private const val SMALLEST_TEXT = 10.5f

private fun bodyHigh(lines: Int, textSize: Float) = lines * textSize * 1.2f + 12f

private fun Spot.meets(o: Spot) = x < o.right && o.x < right && y < o.bottom && o.y < bottom

/** Text sizes to try, the largest first. Where there's no room, the words stop growing with the phone's text. */
private fun textSizes(text: Float) = generateSequence(TEXT * text) { it - 0.5f }.takeWhile { it >= SMALLEST_TEXT }

/**
 * A bubble over the gift, clear of the buttons, the window and the name. The pet gets smaller rather than have its
 * [face] covered. Null where there's no room. [measure] gives the width of some words at a text size, both in dp.
 */
internal fun PetPlan.giftBubble(words: List<String>, w: Float, text: Float, face: Face, measure: (String, Float) -> Float): Bubble? {
    val middle = gift.x + gift.w / 2
    val taken = listOfNotNull(buttons, name, window, shelf)
    for (size in textSizes(text)) for (lines in listOf(words, listOf(words.joinToString(" "))).distinct()) {
        val wide = lines.maxOf { measure(it, size) } + SIDES
        val high = bodyHigh(lines.size, size)
        val body = if (cares == Cares.Beside) {
            // The buttons are right beside the gift, so it goes above them, with a longer tail.
            Spot(middle + 6f - wide, buttons.y - 2f - high, wide, high)
        } else {
            val most = (if (cares == Cares.Column || cares == Cares.Pills) buttons.x else w) - 3f
            Spot((middle - wide / 2).coerceAtMost(most - wide), gift.y + 6f - TAIL - high, wide, high)
        }
        if (body.x < 3f || body.y < 3f || taken.any { it.meets(body) }) continue
        val here = stepBack(body, face) ?: continue
        return Bubble(lines, size, body, Tip(middle - 2f, if (cares == Cares.Beside) gift.y + 4f else body.bottom + TAIL), here)
    }
    return null
}

/** The pet, no larger than leaves its face clear of [body]. Null if it would get too small. */
private fun PetPlan.stepBack(body: Spot, face: Face): Spot? {
    var side = pet.w
    while (side >= pet.w * 0.6f) {
        val y = pet.bottom - side
        // It keeps to its own side of the widget.
        val x = if (cares == Cares.Beside) pet.right - side else pet.x
        val seen = Spot(x + side * 0.15f, y + side * face.top, side * (face.right - 0.15f), side * (face.bottom - face.top))
        if (!seen.meets(body)) return Spot(x, y, side, side)
        side -= 2f
    }
    return null
}

/**
 * A bubble above the pet with what it asks. The pet gets smaller to make room. On the small layouts the bubble takes
 * the place of the name or of the line under it. Null where the pet would get too small.
 */
internal fun PetPlan.askBubble(words: String, w: Float, text: Float, face: Face, measure: (String, Float) -> Float): Bubble? {
    val underName = 12f + 21f * text
    // Where the bubble may go, and which words that takes the place of.
    class Room(val left: Float, val top: Float, val right: Float, val hides: Hides = Hides.Nothing)
    val rooms = when (cares) {
        // On a tall phone the pet stands well below the button, so the bubble may fit between them.
        Cares.One -> listOf(Room(4f, buttons.bottom + 4f, w - 4f), Room(6f, 6f, buttons.x - 5f, Hides.Name))
        Cares.Column -> listOf(Room(6f, 6f, buttons.x - 5f, Hides.Name))
        Cares.Beside -> listOf(Room(name.right + 2f, 6f, w - 6f))
        Cares.Pills -> listOf(Room(10f, underName, buttons.x - 5f, Hides.Line))
        Cares.Row, Cares.NamedRow, Cares.PillRow -> if (shelf == null) {
            listOf(Room(7f, underName, (window?.x ?: w) - 6f, Hides.Line))
        } else {
            // Between the shelf and the window, or under both.
            listOfNotNull(
                window?.let { Room(shelf.right + 5f, shelf.y - 4f, it.x - 5f) },
                window?.let { Room(shelf.right + 5f, maxOf(it.bottom, name.bottom) + 4f, w - 6f) },
                Room(7f, maxOf(shelf.bottom, window?.bottom ?: 0f) + 4f, w - 7f),
            )
        }
    }
    val split = words.indices.filter { words[it] == ' ' }.map { listOf(words.take(it), words.drop(it + 1)) }
    for (size in textSizes(text)) {
        val ways = listOfNotNull(listOf(words), split.minByOrNull { two -> two.maxOf { measure(it, size) } })
        val best = rooms.flatMap { room -> ways.mapNotNull { askIn(room.left, room.top, room.right, room.hides, it, size, face, measure) } }.maxByOrNull { it.pet.w }
        if (best != null) return best
    }
    return null
}

private fun PetPlan.askIn(left: Float, top: Float, right: Float, hides: Hides, lines: List<String>, size: Float, face: Face, measure: (String, Float) -> Float): Bubble? {
    val wide = lines.maxOf { measure(it, size) } + SIDES
    val high = bodyHigh(lines.size, size)
    val side = minOf(pet.w, (pet.bottom - top - high - TAIL) / (1 - face.head))
    if (wide > right - left || side < pet.w * 0.55f) return null
    val here = Spot(pet.x + (pet.w - side) / 2, pet.bottom - side, side, side)
    val head = here.x + side * (if (face.head < 0.1f) 0.36f else 0.48f)
    val body = Spot((head - wide / 2).coerceIn(left, right - wide), maxOf(top, here.y + side * face.head - TAIL - high), wide, high)
    return Bubble(lines, size, body, Tip(head.coerceIn(body.x + 12f, body.right - 12f), body.bottom + TAIL), here, hides)
}

/** Draws a bubble in the style of the pets: a warm paper with a brown outline. The same in the dark, like the pets. */
internal object BubbleArt {
    private const val OUTLINE = 0xFF3E1C0A.toInt()
    private const val TOP = 0xFFFFFEF9.toInt()
    private const val LOW = 0xFFFFF1D8.toInt()
    private const val SHADE = 0xFFF7D9AE.toInt()
    private const val CALL = 0xFFC8321F.toInt()

    private fun letters(context: Context) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = ResourcesCompat.getFont(context, R.font.nunito_w800)
        textAlign = Paint.Align.CENTER
    }

    fun measure(context: Context): (String, Float) -> Float {
        val paint = letters(context)
        return { words, size -> paint.textSize = size; paint.measureText(words) }
    }

    fun draw(context: Context, bubble: Bubble): Bitmap {
        val whole = bubble.whole
        // Sharp enough at 3, and no larger than a widget may send.
        val scale = context.resources.displayMetrics.density.coerceIn(1f, 3f)
        val bitmap = Bitmap.createBitmap((whole.w * scale).toInt().coerceAtLeast(1), (whole.h * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(bitmap.width / whole.w, bitmap.height / whole.h)
        canvas.translate(-whole.x, -whole.y)
        val body = bubble.body
        val shape = outline(body, bubble.tail)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        canvas.save()
        canvas.translate(0f, Bubble.SHADOW)
        canvas.drawPath(shape, paint.apply { color = OUTLINE; alpha = 50 })
        canvas.restore()
        paint.alpha = 255
        paint.shader = LinearGradient(0f, body.y + body.h * 0.35f, 0f, body.bottom, TOP, LOW, Shader.TileMode.CLAMP)
        canvas.drawPath(shape, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        canvas.save()
        canvas.clipPath(shape)
        canvas.drawPath(outline(body.copy(y = body.y - 1.5f), null), paint.apply { color = SHADE; strokeWidth = 3.5f })
        canvas.restore()
        canvas.drawPath(shape, paint.apply { color = OUTLINE; strokeWidth = 2.2f })

        val words = letters(context).apply { textSize = bubble.textSize }
        val high = bubble.textSize * 1.2f
        val first = body.y + (body.h - high * bubble.lines.size) / 2 + high / 2 - (words.ascent() + words.descent()) / 2
        bubble.lines.forEachIndexed { i, line ->
            words.color = if (line == GIFT_WORDS.last()) CALL else OUTLINE
            canvas.drawText(line, body.x + body.w / 2, first + i * high, words)
        }
        return bitmap
    }

    /** A rounded box whose top swells a little, and a tail that curls to its tip, all in one line. */
    private fun outline(b: Spot, tail: Tip?) = Path().apply {
        val r = minOf(b.h / 2, 15f)
        val c = r * 0.42f
        moveTo(b.x + r, b.y + 0.8f)
        quadTo(b.x + b.w / 2, b.y - 0.6f, b.right - r, b.y + 0.8f)
        cubicTo(b.right - c, b.y + 0.8f, b.right, b.y + c, b.right, b.y + r)
        lineTo(b.right, b.bottom - r)
        cubicTo(b.right, b.bottom - c, b.right - c, b.bottom, b.right - r, b.bottom)
        if (tail != null) {
            val foot = tail.x.coerceIn(b.x + r + 5f, b.right - r - 5f)
            lineTo(foot + 6f, b.bottom)
            quadTo(foot + 5f, b.bottom + (tail.y - b.bottom) * 0.6f, tail.x, tail.y)
            quadTo(foot - 1f, b.bottom + (tail.y - b.bottom) * 0.5f, foot - 5f, b.bottom)
        }
        lineTo(b.x + r, b.bottom)
        cubicTo(b.x + c, b.bottom, b.x, b.bottom - c, b.x, b.bottom - r)
        lineTo(b.x, b.y + r)
        cubicTo(b.x, b.y + c, b.x + c, b.y + 0.8f, b.x + r, b.y + 0.8f)
        close()
    }
}
