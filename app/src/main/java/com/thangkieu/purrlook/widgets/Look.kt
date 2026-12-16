package com.thangkieu.purrlook.widgets

import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider

/** Widget colours for light and dark home screens. Up is blue and down is orange, each with its own arrow. */
object Look {
    val background = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF1B1F22))
    val text = ColorProvider(day = Color(0xFF14181C), night = Color(0xFFF1F3F4))
    val muted = ColorProvider(day = Color(0xFF5F6B73), night = Color(0xFFA9B4BA))
    val up = ColorProvider(day = Color(0xFF1D5FD1), night = Color(0xFF8AB4FF))
    val down = ColorProvider(day = Color(0xFFB44A00), night = Color(0xFFFFA266))
    val accent = ColorProvider(day = Color(0xFF0E6E66), night = Color(0xFF6FD3C7))
    val chip = ColorProvider(day = Color(0xFFEEF3F2), night = Color(0xFF2A3133))
    val alert = down
}
