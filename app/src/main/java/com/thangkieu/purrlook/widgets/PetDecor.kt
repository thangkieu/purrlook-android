package com.thangkieu.purrlook.widgets

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.Festival

/** A drawing in its two versions. [phone] is the one that follows the phone's own light or dark theme. */
internal class Drawing(@DrawableRes val phone: Int, @DrawableRes val light: Int, @DrawableRes val dark: Int)

/**
 * The room dressed up for a holiday. The dark room keeps its usual wall and floor, so only the rug has a dark colour
 * here. The widget is a still picture, so nothing twinkles.
 */
internal class Decor(
    val wall: Color,
    val floor: Color,
    val skirting: Color,
    val rug: Pair<Color, Color>,
    val rugEdge: Pair<Color, Color>,
    /** Strung across the wall, cropped to the widget's width. */
    val string: Drawing,
    /** Stands on the floor, 100 wide to 120 high. */
    val onFloor: Drawing,
    /** Goes over the window, by day and after dark. It goes by the hour like the window, not by the theme. */
    val onWindow: Pair<Int, Int>,
    /** Goes over the fish bowl, the same size as its picture. One version, since the bowl looks the same in the dark. */
    @DrawableRes val onBowl: Int,
)

internal val Festival.decor: Decor
    get() = when (this) {
        Festival.Christmas -> Decor(
            wall = Color(0xFFDCEBDC),
            floor = Color(0xFFB3D0B9),
            skirting = Color(0xFF95B99E),
            rug = Color(0xFFD8402F) to Color(0xFF8D2F3C),
            rugEdge = Color.White to Color(0xFFC5BCE4),
            string = Drawing(R.drawable.pet_festive_christmas_string, R.drawable.pet_festive_christmas_string_light, R.drawable.pet_festive_christmas_string_dark),
            onFloor = Drawing(R.drawable.pet_festive_christmas_floor, R.drawable.pet_festive_christmas_floor_light, R.drawable.pet_festive_christmas_floor_dark),
            onWindow = R.drawable.pet_festive_christmas_window_light to R.drawable.pet_festive_christmas_window_dark,
            onBowl = R.drawable.pet_festive_christmas_bowl,
        )
    }
