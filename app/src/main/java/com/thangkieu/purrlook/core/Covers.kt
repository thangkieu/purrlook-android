package com.thangkieu.purrlook.core

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

/**
 * One of your own covers, a photo or a video's still: the point ([x], [y]) of the picture (0 to 1) that sits in the
 * middle of the cover, and how far it is zoomed in.
 */
@Serializable
data class CoverRef(val id: String, val zoom: Float = 1f, val x: Float = 0.5f, val y: Float = 0.4f)

/** When the cover moves on to your next one. Only matters with two or more. */
@Serializable
enum class CoverChange(val label: String) {
    Off("Off"),
    Open("On open"),
    Hour("Hourly"),
    Day("Daily"),
}

/** What a tap on the cover does. */
@Serializable
enum class CoverTap(val label: String) {
    Next("Next photo"),
    Covers("Your photos"),
    Nothing("Nothing"),
}

/** Your own covers and how they behave, with the same choices as Purrdo's header photos. */
@Serializable
data class CoverSettings(
    /** In your own order, which is the order they take turns in. */
    val list: List<CoverRef> = emptyList(),
    /** The one on show, or [Covers.PAINTED] for the painted cat while keeping your own. */
    val shownId: String? = null,
    val change: CoverChange = CoverChange.Day,
    val changedAt: Long = 0,
    val tap: CoverTap = CoverTap.Next,
    /** How much the picture is darkened, 0 to 0.7. */
    val dim: Float = 0f,
    /** How soft it is: 0 off, 1/3 light, 2/3 medium, 1 strong. */
    val blur: Float = 0f,
    /** Take the app's colours from the picture. */
    val match: Boolean = true,
) {
    /** Your cover on show, or null for the painted cat. */
    val shown: CoverRef? get() = if (shownId == Covers.PAINTED) null else list.firstOrNull { it.id == shownId } ?: list.firstOrNull()

    /** Adds covers and shows the first of them. */
    fun plus(added: List<CoverRef>, now: Long): CoverSettings =
        if (added.isEmpty()) this else copy(list = list + added, shownId = added.first().id, changedAt = now)

    fun showing(id: String, now: Long): CoverSettings = copy(shownId = id, changedAt = now)

    fun placing(ref: CoverRef): CoverSettings = copy(list = list.map { if (it.id == ref.id) ref else it })

    /** Removing the cover on show moves on to the one after it. */
    fun without(id: String): CoverSettings {
        val left = list.filter { it.id != id }
        val next = if (shown?.id == id) Covers.next(list, id)?.id?.takeIf { it != id } else shownId
        return copy(list = left, shownId = if (left.isEmpty()) null else next)
    }

    /** Moves a cover to place [to] in your order. The one on show stays on show. */
    fun moved(id: String, to: Int): CoverSettings {
        val ref = list.firstOrNull { it.id == id } ?: return this
        val left = list - ref
        val order = left.toMutableList().apply { add(to.coerceIn(0, left.size), ref) }
        return if (order == list) this else copy(list = order, shownId = showing)
    }

    /** What to remember about cover [id] before removing it, so [back] can undo that. */
    fun removal(id: String): RemovedCover? =
        list.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { RemovedCover(list[it], it, showing) }

    /** Undoes a removal: the cover goes back to its place, and on show if it was. */
    fun back(r: RemovedCover, now: Long): CoverSettings {
        if (list.size >= Covers.MAX || list.any { it.id == r.ref.id }) return this
        val order = list.toMutableList().apply { add(r.at.coerceIn(0, size), r.ref) }
        return when {
            r.showing == r.ref.id -> copy(list = order, shownId = r.ref.id, changedAt = now)
            // The painted cat was picked, which removing the last cover forgets.
            list.isEmpty() -> copy(list = order, shownId = r.showing)
            else -> copy(list = order, shownId = showing)
        }
    }

    /** Only the covers in [have], whose pictures are on this phone. */
    fun only(have: Set<String>): CoverSettings {
        val left = list.filter { it.id in have }
        return if (left.size == list.size) this else copy(list = left)
    }

    /** The choice of what shows, spelled out: a cover's id, [Covers.PAINTED], or null without any covers. */
    private val showing: String? get() = if (shownId == Covers.PAINTED) shownId else shown?.id

    /** Moves on to your next cover. The painted cat stays until you pick something else. */
    fun next(now: Long): CoverSettings {
        val current = shown
        return if (current == null || list.size < 2) this else copy(shownId = Covers.next(list, current.id)?.id, changedAt = now)
    }

    fun nextIfDue(now: Long, opened: Boolean): CoverSettings = if (Covers.isDue(change, changedAt, now, opened)) next(now) else this
}

/** A cover you removed, with its place in your order and what was [showing] then. */
data class RemovedCover(val ref: CoverRef, val at: Int, val showing: String?)

/** The rules for your own covers, the same as Purrdo's. Apart from Android so they can be tested. */
object Covers {
    const val MAX = 12

    /** [CoverSettings.shownId] for the painted cover with the cat. */
    const val PAINTED = "painted"

    private val idShape = Regex("[A-Za-z0-9-]{1,64}")

    /** Whether [id] looks like one Purr Widgets makes. Ids from a backup become file names, so anything else is refused. */
    fun isId(id: String) = idShape.matches(id)

    /**
     * Which place in the grid of tiles the point ([x], [y]) is nearest to. The grid has [columns] tiles of [size]
     * with [gap] between them on each row.
     */
    fun place(x: Float, y: Float, size: Float, gap: Float, columns: Int): Int {
        val step = size + gap
        val column = ((x + gap / 2) / step).toInt().coerceIn(0, columns - 1)
        return ((y + gap / 2) / step).toInt().coerceAtLeast(0) * columns + column
    }

    /** The cover after [currentId], going back to the first after the last. */
    fun next(list: List<CoverRef>, currentId: String?): CoverRef? =
        if (list.isEmpty()) null else list[(list.indexOfFirst { it.id == currentId } + 1) % list.size]

    /** Whether it's time for the next cover. [opened] is true when you have just opened Purr Widgets. */
    fun isDue(mode: CoverChange, changedAt: Long, now: Long, opened: Boolean, zone: ZoneId = ZoneId.systemDefault()): Boolean = when (mode) {
        CoverChange.Off -> false
        CoverChange.Open -> opened
        CoverChange.Hour -> now - changedAt >= 60 * 60 * 1000L || now < changedAt
        CoverChange.Day -> day(changedAt, zone) != day(now, zone)
    }

    private fun day(at: Long, zone: ZoneId) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

    /** How strong the shade behind pale words has to be (0 to 1) so they read on the brightest part of these pixels. */
    fun shadeNeeded(px: IntArray): Float {
        fun lin(v: Float): Double = if (v <= 0.04045f) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        fun light(p: Int, a: Float): Double {
            val k = (1f - a) / 255f
            return 0.2126 * lin((p shr 16 and 0xFF) * k + SHADE_R * a) +
                0.7152 * lin((p shr 8 and 0xFF) * k + SHADE_G * a) +
                0.0722 * lin((p and 0xFF) * k + SHADE_B * a)
        }
        if (px.isEmpty()) return MIN_SHADE
        // The brightest 2% is left out, so one tiny sparkle doesn't darken the whole picture.
        val bright = px.sortedByDescending { light(it, 0f) }[(px.size * 0.02f).toInt()]
        var a = MIN_SHADE
        while (a < 0.9f && light(bright, a) > 0.115) a += 0.01f
        return a
    }

    private const val MIN_SHADE = 0.5f

    /** The shade's own colour, a very dark blue. */
    const val SHADE_R = 0.04f
    const val SHADE_G = 0.07f
    const val SHADE_B = 0.09f
}

/** Where a picture is drawn inside a box: its top left corner and size, all in the box's own units. */
data class CoverFrame(val left: Float, val top: Float, val width: Float, val height: Float)

/** Fills a box with a picture, with the ref's point as near to the middle as it can be without showing an edge. */
fun CoverRef.frame(imageW: Int, imageH: Int, boxW: Float, boxH: Float): CoverFrame {
    val k = max(boxW / imageW, boxH / imageH) * zoom.coerceAtLeast(1f)
    val w = imageW * k
    val h = imageH * k
    return CoverFrame(
        left = (boxW / 2f - x * w).coerceIn(min(0f, boxW - w), 0f),
        top = (boxH / 2f - y * h).coerceIn(min(0f, boxH - h), 0f),
        width = w,
        height = h,
    )
}

/** Moves a cover by a drag. Starts from what is really on show, so a drag never has slack to take up first. */
fun CoverRef.dragged(imageW: Int, imageH: Int, boxW: Float, boxH: Float, panX: Float, panY: Float, zoomBy: Float): CoverRef {
    val now = frame(imageW, imageH, boxW, boxH)
    val newZoom = (zoom * zoomBy).coerceIn(1f, 4f)
    val grown = newZoom / zoom
    val moved = copy(
        zoom = newZoom,
        x = (boxW / 2f - now.left) / now.width - panX / (now.width * grown),
        y = (boxH / 2f - now.top) / now.height - panY / (now.height * grown),
    )
    val f = moved.frame(imageW, imageH, boxW, boxH)
    return moved.copy(x = (boxW / 2f - f.left) / f.width, y = (boxH / 2f - f.top) / f.height)
}
