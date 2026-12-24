package com.thangkieu.purrlook.widgets

import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.Home
import com.thangkieu.purrlook.core.PetConfig

/** How the Feed, Play and Clean buttons sit. */
internal enum class Cares {
    /** Only the lowest need, top right. */
    One,
    /** Down the right side, no words. */
    Column,
    /** In a row on the left of the pet, under the name. */
    Beside,
    /** In a row under the pet, no words. */
    Row,
    /** In a row under the pet, each with its word below. */
    NamedRow,
    /** Down the right side, each with its word and number. */
    Pills,
    /** In a row under the pet, each with its word and number. */
    PillRow,
}

/** A place on the widget in dp, from its top left corner. */
internal data class Spot(val x: Float, val y: Float, val w: Float, val h: Float) {
    val right get() = x + w
    val bottom get() = y + h
}

/** Where everything goes at one widget size, in dp. */
internal data class PetPlan(
    val cares: Cares,
    /** All the buttons together. */
    val buttons: Spot,
    val pet: Spot,
    /** Top edge of the floor. */
    val floor: Float,
    val name: Spot,
    /** The line under the name. The smallest layouts have no room for it. */
    val line: Boolean,
    /** The bar that shows how far the pet has grown. Only the largest layout has it. */
    val growth: Spot?,
    val gift: Spot,
    val window: Spot?,
    val shelf: Spot?,
    /** Top of what's strung across the wall at a holiday: under the name, or under the shelf. */
    val string: Float,
    /** Where a holiday's big piece stands, against the wall. Null where the pet or the buttons need the space. */
    val corner: Spot? = null,
)

/**
 * A home that stands in the room, with the pet in it. [shape] is the height of its [picture] for a width of 1, [petSize]
 * the pet's size next to one out in the room, and [ground] how far up the picture the pet's feet are, from 0 to 1.
 */
internal data class Scene(val picture: Int, val shape: Float, val petSize: Float, val ground: Float)

/** Null for a pet that lives out in the room, on the rug. */
internal val Home.scene: Scene?
    get() = when (this) {
        Home.Room -> null
        Home.Bowl -> Scene(R.drawable.pet_tank, shape = 622f / 760f, petSize = 0.66f, ground = 0.13f)
    }

/** The pet's own home, where another pet would stand. */
internal fun PetPlan.home(scene: Scene): Spot = (pet.w * scene.shape).let { high -> Spot(pet.x, pet.bottom - high, pet.w, high) }

/** Whether a holiday's big piece shows enough beside the pet's own home, which hides more than the pet alone. */
internal fun PetPlan.cornerShows(scene: Scene?): Boolean = corner != null && (scene == null || home(scene).x - corner.x >= corner.w * 0.45f)

/** The pet's picture in its home. */
internal fun PetPlan.petIn(scene: Scene): Spot {
    val side = pet.w * scene.petSize
    val home = home(scene)
    return Spot(pet.x + (pet.w - side) / 2, home.bottom - home.h * scene.ground - side, side, side)
}

/**
 * Three boxes in a row for hide and seek, on the floor where the pet stands and clear of the buttons. Null on a
 * widget too narrow for three that are easy to tap.
 */
internal fun PetPlan.places(w: Float): List<Spot>? {
    val from = if (cares == Cares.Beside) buttons.right else 0f
    val to = if (cares == Cares.Column || cares == Cares.Pills) buttons.x else w
    val each = (to - from) / PetConfig.PLACES
    if (each < RING) return null
    // The one button of the smallest layout is above the last box.
    val high = maxOf(RING, minOf(each, pet.h, if (cares == Cares.One) pet.bottom - buttons.bottom else pet.h))
    return List(PetConfig.PLACES) { Spot(from + it * each, pet.bottom - high, each, high) }
}

/** Where the pet pops out of [place]: larger than the boxes, so it's easy to see on a small widget too. */
internal fun PetPlan.popOut(place: Spot, w: Float): Spot {
    val side = maxOf(pet.w * 0.8f, minOf(place.w, place.h))
    return Spot((place.x + (place.w - side) / 2).coerceIn(0f, w - side), pet.bottom - side, side, side)
}

/** A button's tap target, and the ring drawn in it. */
internal const val RING = 48f
private const val GIFT = 48f
private const val SHELF_W = 116f
private const val SHELF_H = 48f

/** The pictures are empty at the top, so a pet's box can reach this much higher than the space it has. */
private const val HEADROOM = 1.15f

/**
 * Lays the pet's room out for a widget of [w] × [h] dp, with the phone's text set [text] times larger than
 * normal. It goes by the space there is, not by cells: a cell is a different size on every phone.
 */
internal fun petPlan(w: Float, h: Float, text: Float): PetPlan {
    val narrow = w < 200f
    val wide = w >= 290f
    val short = h < 225f
    val tall = h >= 325f
    val head = 10f + 39f * text
    val word = 17f * text
    val pill = RING + 10f + 50f * text
    val pillsHigh = RING * 3 + 10f

    val cares = when {
        short && wide -> Cares.Beside
        short && !narrow && h >= RING * 3 + 16f -> Cares.Column
        short -> Cares.One
        narrow -> Cares.Row
        !wide -> Cares.NamedRow
        !tall && h >= head + pillsHigh + 16f -> Cares.Pills
        tall && (w - 32f) / 3 >= RING + 4f + 42f * text -> Cares.PillRow
        else -> Cares.NamedRow
    }
    // A small widget with very large text keeps the buttons and gives up the words.
    fun nameSpot(x: Float, right: Float) = Spot(x, 0f, right - x, maxOf(RING, head))
    fun box(x: Float, bottom: Float, side: Float) = Spot(x, h - bottom - side, side, side)
    fun giftSpot(x: Float, bottom: Float) = Spot(x, h - bottom - GIFT, GIFT, GIFT)
    fun floorUnder(pet: Spot) = pet.bottom - pet.h * 0.26f
    // Without the line under it, the name ends sooner.
    val underName = 12f + 22f * text
    /** Its foot is a little in front of the wall. It gets smaller rather than reach what's above, [top]. */
    fun cornerSpot(pet: Spot, x: Float, top: Float, most: Float): Spot? {
        val bottom = minOf(floorUnder(pet) + 20f, pet.bottom)
        val high = minOf(most, bottom - top)
        return if (high < 56f) null else Spot(x, bottom - high, high / 1.2f, high)
    }

    return when (cares) {
        Cares.One -> {
            val pet = box(0f, 4f, minOf(w - 8f, h - 16f, 260f))
            PetPlan(
                cares, Spot(w - RING - 8f, 8f, RING, RING), pet, floorUnder(pet),
                Spot(14f, 0f, w - RING - 24f, RING), line = false, growth = null,
                gift = giftSpot(w - GIFT - 2f, 2f), window = null, shelf = null, string = underName,
            )
        }
        Cares.Column -> {
            val gap = ((h - 16f - RING * 3) / 2).coerceAtMost(4f)
            val buttons = Spot(w - RING - 8f, 8f, RING, RING * 3 + gap * 2)
            val room = buttons.x - 4f
            val side = minOf(h - 16f, room, 260f)
            val pet = box((room - side) / 3, 4f, side)
            PetPlan(
                cares, buttons, pet, floorUnder(pet), Spot(14f, 0f, room - 14f, RING), line = false, growth = null,
                gift = giftSpot(minOf(room - GIFT, pet.x + side * 0.85f), 2f), window = null, shelf = null, string = underName,
            )
        }
        Cares.Beside -> {
            val side = minOf(h - 10f, w * 0.47f, 260f)
            val pet = box(w - side, 4f, side)
            val right = pet.x - 8f
            val buttonsW = minOf(right - 10f, 210f)
            // The words go when the name and the buttons already fill the height.
            val named = h >= head + RING + word + 10f
            val buttonsH = RING + if (named) word else 0f
            PetPlan(
                cares, Spot(10f, h - 8f - buttonsH, buttonsW, buttonsH), pet, floorUnder(pet),
                Spot(14f, 0f, right - 14f, minOf(maxOf(RING, head), h - 8f - buttonsH)), line = h >= head + RING + 8f, growth = null,
                gift = giftSpot(right, 2f), window = null, shelf = null, string = head,
            )
        }
        Cares.Row -> {
            val under = RING + 8f
            val shelf = if (tall) Spot((w - SHELF_W) / 2, head + 6f, SHELF_W, SHELF_H) else null
            val top = shelf?.bottom ?: head
            val pet = box(0f, under, minOf(w - 4f, (h - under - top) * HEADROOM, 260f))
            PetPlan(
                cares, Spot(5f, h - 8f - RING, w - 10f, RING), pet, floorUnder(pet),
                nameSpot(14f, w - 8f), line = true, growth = null,
                gift = giftSpot(w - GIFT - 2f, under - 2f), window = null, shelf = shelf, string = top + 4f,
            )
        }
        Cares.NamedRow -> {
            val under = RING + word + 8f
            val window = Spot(w - 68f, 14f, 54f, 60f)
            val shelf = if (tall) Spot(14f, head + 4f, SHELF_W, SHELF_H) else null
            val top = shelf?.bottom ?: head
            val side = minOf(w - 58f, (h - under - top) * HEADROOM, 260f).coerceAtLeast(48f)
            val pet = box(((w - side) / 2 - 6f).coerceIn(0f, w - side), under, side)
            PetPlan(
                cares, Spot(12f, h - 6f - RING - word, w - 24f, RING + word), pet, floorUnder(pet),
                nameSpot(14f, window.x - 6f), line = true, growth = null,
                gift = giftSpot(minOf(w - GIFT - 4f, pet.x + side * 0.86f), under), window = window, shelf = shelf,
                string = top + 4f, corner = cornerSpot(pet, 0f, top, 94f),
            )
        }
        Cares.Pills -> {
            val buttons = Spot(w - pill - 12f, h - 12f - pillsHigh, pill, pillsHigh)
            val high = minOf(64f, buttons.y - 14f - 8f)
            val window = if (high >= 44f) Spot(w - 86f, 14f, 70f, high) else null
            val side = minOf(buttons.x - 2f, (h - 4f - head) * 1.1f, 260f)
            val pet = box(0f, 4f, side)
            PetPlan(
                cares, buttons, pet, floorUnder(pet), nameSpot(14f, window?.let { it.x - 6f } ?: (w - 10f)), line = true, growth = null,
                gift = giftSpot(buttons.x - GIFT, 4f), window = window, shelf = null, string = head + 2f,
            )
        }
        Cares.PillRow -> {
            val under = RING + 20f
            val window = Spot(w - 90f, 16f, 74f, 78f)
            val shelf = Spot(14f, head + 15f, SHELF_W, SHELF_H)
            val side = minOf(w - 70f, (h - under - shelf.bottom) * HEADROOM, 260f)
            val pet = box((w - side) * 0.62f, under, side)
            PetPlan(
                cares, Spot(10f, h - 10f - RING, w - 20f, RING), pet, floorUnder(pet),
                nameSpot(14f, window.x - 6f), line = true, growth = Spot(14f, head + 3f, SHELF_W, 6f),
                gift = giftSpot(minOf(w - GIFT - 4f, pet.x + side * 0.92f), under), window = window, shelf = shelf,
                string = shelf.bottom + 4f, corner = cornerSpot(pet, 2f, shelf.bottom + 4f, 115f),
            )
        }
    }
}
