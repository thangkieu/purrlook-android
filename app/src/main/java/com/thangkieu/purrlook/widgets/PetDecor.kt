package com.thangkieu.purrlook.widgets

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.Festival

/** A picture in its two versions. [phone] is the one that follows the phone's own light or dark theme. */
internal class Drawing(@DrawableRes val phone: Int, @DrawableRes val light: Int, @DrawableRes val dark: Int)

/** The room dressed up for a holiday. The widget is a still picture, so nothing twinkles. */
internal class Decor(
    /** The wall's own colour by day, for behind its picture. */
    val paint: Color,
    /** The wall and the floor are cropped to their space, and the skirting is stretched along it. */
    val wall: Drawing,
    val skirting: Drawing,
    val floor: Drawing,
    /** Under a pet that lives out in the room. */
    val rug: Drawing,
    /** The big piece on the floor, 100 wide to 120 high. */
    val corner: Drawing,
    /** Strung across the wall, cropped to the widget's width. */
    val string: Drawing,
    /** The window by day and after dark. It goes by the hour, not by the theme. */
    val window: Pair<Int, Int>,
    /** Goes over the fish bowl, the same size as its picture. One version, since the bowl looks the same in the dark. */
    @DrawableRes val onBowl: Int,
)

internal val Festival.decor: Decor
    get() = when (this) {
        Festival.Christmas -> Decor(
            paint = Color(0xFFDCEBDC),
            wall = Drawing(R.drawable.pet_festive_christmas_wall, R.drawable.pet_festive_christmas_wall_light, R.drawable.pet_festive_christmas_wall_dark),
            skirting = Drawing(R.drawable.pet_festive_christmas_skirting, R.drawable.pet_festive_christmas_skirting_light, R.drawable.pet_festive_christmas_skirting_dark),
            floor = Drawing(R.drawable.pet_festive_christmas_floor, R.drawable.pet_festive_christmas_floor_light, R.drawable.pet_festive_christmas_floor_dark),
            rug = Drawing(R.drawable.pet_festive_christmas_rug, R.drawable.pet_festive_christmas_rug_light, R.drawable.pet_festive_christmas_rug_dark),
            corner = Drawing(R.drawable.pet_festive_christmas_corner, R.drawable.pet_festive_christmas_corner_light, R.drawable.pet_festive_christmas_corner_dark),
            string = Drawing(R.drawable.pet_festive_christmas_string, R.drawable.pet_festive_christmas_string_light, R.drawable.pet_festive_christmas_string_dark),
            window = R.drawable.pet_festive_christmas_window_light to R.drawable.pet_festive_christmas_window_dark,
            onBowl = R.drawable.pet_festive_christmas_bowl,
        )
        Festival.NewYear -> Decor(
            paint = Color(0xFFFFE3D3),
            wall = Drawing(R.drawable.pet_festive_cny_wall, R.drawable.pet_festive_cny_wall_light, R.drawable.pet_festive_cny_wall_dark),
            skirting = Drawing(R.drawable.pet_festive_cny_skirting, R.drawable.pet_festive_cny_skirting_light, R.drawable.pet_festive_cny_skirting_dark),
            floor = Drawing(R.drawable.pet_festive_cny_floor, R.drawable.pet_festive_cny_floor_light, R.drawable.pet_festive_cny_floor_dark),
            rug = Drawing(R.drawable.pet_festive_cny_rug, R.drawable.pet_festive_cny_rug_light, R.drawable.pet_festive_cny_rug_dark),
            corner = Drawing(R.drawable.pet_festive_cny_corner, R.drawable.pet_festive_cny_corner_light, R.drawable.pet_festive_cny_corner_dark),
            string = Drawing(R.drawable.pet_festive_cny_string, R.drawable.pet_festive_cny_string_light, R.drawable.pet_festive_cny_string_dark),
            window = R.drawable.pet_festive_cny_window_light to R.drawable.pet_festive_cny_window_dark,
            onBowl = R.drawable.pet_festive_cny_bowl,
        )
        Festival.Raya -> Decor(
            paint = Color(0xFFFBF1CC),
            wall = Drawing(R.drawable.pet_festive_raya_wall, R.drawable.pet_festive_raya_wall_light, R.drawable.pet_festive_raya_wall_dark),
            skirting = Drawing(R.drawable.pet_festive_raya_skirting, R.drawable.pet_festive_raya_skirting_light, R.drawable.pet_festive_raya_skirting_dark),
            floor = Drawing(R.drawable.pet_festive_raya_floor, R.drawable.pet_festive_raya_floor_light, R.drawable.pet_festive_raya_floor_dark),
            rug = Drawing(R.drawable.pet_festive_raya_rug, R.drawable.pet_festive_raya_rug_light, R.drawable.pet_festive_raya_rug_dark),
            corner = Drawing(R.drawable.pet_festive_raya_corner, R.drawable.pet_festive_raya_corner_light, R.drawable.pet_festive_raya_corner_dark),
            string = Drawing(R.drawable.pet_festive_raya_string, R.drawable.pet_festive_raya_string_light, R.drawable.pet_festive_raya_string_dark),
            window = R.drawable.pet_festive_raya_window_light to R.drawable.pet_festive_raya_window_dark,
            onBowl = R.drawable.pet_festive_raya_bowl,
        )
        Festival.National -> Decor(
            paint = Color(0xFFFDECEB),
            wall = Drawing(R.drawable.pet_festive_national_wall, R.drawable.pet_festive_national_wall_light, R.drawable.pet_festive_national_wall_dark),
            skirting = Drawing(R.drawable.pet_festive_national_skirting, R.drawable.pet_festive_national_skirting_light, R.drawable.pet_festive_national_skirting_dark),
            floor = Drawing(R.drawable.pet_festive_national_floor, R.drawable.pet_festive_national_floor_light, R.drawable.pet_festive_national_floor_dark),
            rug = Drawing(R.drawable.pet_festive_national_rug, R.drawable.pet_festive_national_rug_light, R.drawable.pet_festive_national_rug_dark),
            corner = Drawing(R.drawable.pet_festive_national_corner, R.drawable.pet_festive_national_corner_light, R.drawable.pet_festive_national_corner_dark),
            string = Drawing(R.drawable.pet_festive_national_string, R.drawable.pet_festive_national_string_light, R.drawable.pet_festive_national_string_dark),
            window = R.drawable.pet_festive_national_window_light to R.drawable.pet_festive_national_window_dark,
            onBowl = R.drawable.pet_festive_national_bowl,
        )
        Festival.MidAutumn -> Decor(
            paint = Color(0xFFD3DAF7),
            wall = Drawing(R.drawable.pet_festive_midautumn_wall, R.drawable.pet_festive_midautumn_wall_light, R.drawable.pet_festive_midautumn_wall_dark),
            skirting = Drawing(R.drawable.pet_festive_midautumn_skirting, R.drawable.pet_festive_midautumn_skirting_light, R.drawable.pet_festive_midautumn_skirting_dark),
            floor = Drawing(R.drawable.pet_festive_midautumn_floor, R.drawable.pet_festive_midautumn_floor_light, R.drawable.pet_festive_midautumn_floor_dark),
            rug = Drawing(R.drawable.pet_festive_midautumn_rug, R.drawable.pet_festive_midautumn_rug_light, R.drawable.pet_festive_midautumn_rug_dark),
            corner = Drawing(R.drawable.pet_festive_midautumn_corner, R.drawable.pet_festive_midautumn_corner_light, R.drawable.pet_festive_midautumn_corner_dark),
            string = Drawing(R.drawable.pet_festive_midautumn_string, R.drawable.pet_festive_midautumn_string_light, R.drawable.pet_festive_midautumn_string_dark),
            window = R.drawable.pet_festive_midautumn_window_light to R.drawable.pet_festive_midautumn_window_dark,
            onBowl = R.drawable.pet_festive_midautumn_bowl,
        )
        Festival.Deepavali -> Decor(
            paint = Color(0xFFFBE0EF),
            wall = Drawing(R.drawable.pet_festive_deepavali_wall, R.drawable.pet_festive_deepavali_wall_light, R.drawable.pet_festive_deepavali_wall_dark),
            skirting = Drawing(R.drawable.pet_festive_deepavali_skirting, R.drawable.pet_festive_deepavali_skirting_light, R.drawable.pet_festive_deepavali_skirting_dark),
            floor = Drawing(R.drawable.pet_festive_deepavali_floor, R.drawable.pet_festive_deepavali_floor_light, R.drawable.pet_festive_deepavali_floor_dark),
            rug = Drawing(R.drawable.pet_festive_deepavali_rug, R.drawable.pet_festive_deepavali_rug_light, R.drawable.pet_festive_deepavali_rug_dark),
            corner = Drawing(R.drawable.pet_festive_deepavali_corner, R.drawable.pet_festive_deepavali_corner_light, R.drawable.pet_festive_deepavali_corner_dark),
            string = Drawing(R.drawable.pet_festive_deepavali_string, R.drawable.pet_festive_deepavali_string_light, R.drawable.pet_festive_deepavali_string_dark),
            window = R.drawable.pet_festive_deepavali_window_light to R.drawable.pet_festive_deepavali_window_dark,
            onBowl = R.drawable.pet_festive_deepavali_bowl,
        )
    }
