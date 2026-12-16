package com.thangkieu.purrlook.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Up = Color(0xFF1D5FD1)
val Down = Color(0xFFB44A00)
val UpDark = Color(0xFF8AB4FF)
val DownDark = Color(0xFFFFA266)

private val Light = lightColorScheme(
    primary = Color(0xFF0E6E66),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBE7),
    onPrimaryContainer = Color(0xFF00201D),
    secondaryContainer = Color(0xFFE3ECEA),
    background = Color(0xFFF6F8F7),
    surface = Color(0xFFF6F8F7),
    surfaceContainer = Color(0xFFFFFFFF),
    error = Color(0xFFB44A00),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF6FD3C7),
    onPrimary = Color(0xFF003732),
    primaryContainer = Color(0xFF0B524C),
    onPrimaryContainer = Color(0xFFCDEBE7),
    background = Color(0xFF121517),
    surface = Color(0xFF121517),
    surfaceContainer = Color(0xFF1B1F22),
    error = Color(0xFFFFA266),
)

@Composable
fun PurrlookTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

@Composable
fun changeColor(direction: Int): Color {
    val dark = isSystemInDarkTheme()
    return when (direction) {
        1 -> if (dark) UpDark else Up
        -1 -> if (dark) DownDark else Down
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
