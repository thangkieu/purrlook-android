package com.thangkieu.purrlook.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Purrlook's teal, the seed every other colour is mixed from, the same way Purrdo builds its colours. */
const val SEED = 0xFF0E6E66.toInt()

/** Builds the app's colours from one seed colour (Purrdo's recipe). */
fun purrColorScheme(seedArgb: Int, dark: Boolean): ColorScheme {
    val seed = Color(seedArgb)
    val white = Color.White
    val black = Color(0xFF0B1418)
    return if (!dark) {
        lightColorScheme(
            primary = seed,
            onPrimary = white,
            primaryContainer = lerp(seed, white, 0.80f),
            onPrimaryContainer = lerp(seed, black, 0.55f),
            secondary = lerp(seed, Color(0xFF50636C), 0.5f),
            onSecondary = white,
            secondaryContainer = lerp(seed, white, 0.86f),
            onSecondaryContainer = lerp(seed, black, 0.6f),
            tertiary = Color(0xFF3B7D4F),
            background = lerp(seed, white, 0.95f),
            onBackground = Color(0xFF10222B),
            surface = lerp(seed, white, 0.95f),
            onSurface = Color(0xFF10222B),
            surfaceVariant = lerp(seed, white, 0.88f),
            onSurfaceVariant = Color(0xFF50636C),
            surfaceContainerLowest = white,
            surfaceContainerLow = lerp(seed, white, 0.97f),
            surfaceContainer = lerp(seed, white, 0.92f),
            surfaceContainerHigh = lerp(seed, white, 0.89f),
            surfaceContainerHighest = lerp(seed, white, 0.85f),
            outline = Color(0xFF7A8A91),
            outlineVariant = lerp(seed, white, 0.78f),
            error = Color(0xFFC2410C),
            onError = white,
            inverseSurface = Color(0xFF1F2E35),
            inverseOnSurface = Color(0xFFEAF1F3),
            inversePrimary = lerp(seed, white, 0.55f),
        )
    } else {
        darkColorScheme(
            primary = lerp(seed, white, 0.50f),
            onPrimary = lerp(seed, black, 0.70f),
            primaryContainer = lerp(seed, black, 0.40f),
            onPrimaryContainer = lerp(seed, white, 0.85f),
            secondary = lerp(seed, white, 0.6f),
            onSecondary = lerp(seed, black, 0.7f),
            secondaryContainer = lerp(seed, black, 0.55f),
            onSecondaryContainer = lerp(seed, white, 0.85f),
            tertiary = Color(0xFF8FD3A2),
            background = lerp(seed, black, 0.88f),
            onBackground = Color(0xFFE6ECEE),
            surface = lerp(seed, black, 0.88f),
            onSurface = Color(0xFFE6ECEE),
            surfaceVariant = lerp(seed, black, 0.75f),
            onSurfaceVariant = Color(0xFFB4C2C8),
            surfaceContainerLowest = lerp(seed, black, 0.80f),
            surfaceContainerLow = lerp(seed, black, 0.84f),
            surfaceContainer = lerp(seed, black, 0.76f),
            surfaceContainerHigh = lerp(seed, black, 0.72f),
            surfaceContainerHighest = lerp(seed, black, 0.68f),
            outline = Color(0xFF8A9AA1),
            outlineVariant = lerp(seed, black, 0.6f),
            error = Color(0xFFFFB4A0),
            onError = Color(0xFF5A1A00),
            inverseSurface = Color(0xFFE6ECEE),
            inverseOnSurface = Color(0xFF1F2E35),
            inversePrimary = seed,
        )
    }
}

private val PurrTypography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    )
}

/** Switching theme eases the colours over about 400 ms instead of snapping. */
@Composable
private fun ColorScheme.animated(): ColorScheme = copy(
    primary = a(primary),
    onPrimary = a(onPrimary),
    primaryContainer = a(primaryContainer),
    onPrimaryContainer = a(onPrimaryContainer),
    secondary = a(secondary),
    secondaryContainer = a(secondaryContainer),
    onSecondaryContainer = a(onSecondaryContainer),
    background = a(background),
    onBackground = a(onBackground),
    surface = a(surface),
    onSurface = a(onSurface),
    surfaceVariant = a(surfaceVariant),
    onSurfaceVariant = a(onSurfaceVariant),
    surfaceContainerLowest = a(surfaceContainerLowest),
    surfaceContainerLow = a(surfaceContainerLow),
    surfaceContainer = a(surfaceContainer),
    surfaceContainerHigh = a(surfaceContainerHigh),
    surfaceContainerHighest = a(surfaceContainerHighest),
    outline = a(outline),
    outlineVariant = a(outlineVariant),
    error = a(error),
)

@Composable
private fun a(c: Color): Color = animateColorAsState(c, tween(420), label = "scheme").value

/** Whether the app is showing dark colours right now, for the price colours. */
val LocalDark = compositionLocalOf { false }

@Composable
fun PurrlookTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = purrColorScheme(SEED, dark).animated(), typography = PurrTypography, content = content)
    }
}

val Up = Color(0xFF1D5FD1)
val Down = Color(0xFFB44A00)
val UpDark = Color(0xFF8AB4FF)
val DownDark = Color(0xFFFFA266)

@Composable
fun changeColor(direction: Int): Color {
    val dark = LocalDark.current
    return when (direction) {
        1 -> if (dark) UpDark else Up
        -1 -> if (dark) DownDark else Down
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
