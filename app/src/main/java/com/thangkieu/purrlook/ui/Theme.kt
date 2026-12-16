@file:OptIn(ExperimentalTextApi::class)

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
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.sp
import com.thangkieu.purrlook.R

/** Purrlook's teal, the accent on the design page. */
const val SEED = 0xFF0E6E66.toInt()

/**
 * The design page's colours: a warm off-white ground, white cards, near-black text and one teal accent.
 * The design shows light only, so dark keeps the same roles on a warm near-black.
 */
fun purrColorScheme(@Suppress("UNUSED_PARAMETER") seedArgb: Int, dark: Boolean): ColorScheme =
    if (!dark) {
        lightColorScheme(
            primary = Color(0xFF0E6E66),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE2ECEA),
            onPrimaryContainer = Color(0xFF0A524C),
            secondary = Color(0xFF50555B),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE2ECEA),
            onSecondaryContainer = Color(0xFF0A524C),
            tertiary = Color(0xFF7A3E00),
            tertiaryContainer = Color(0xFFFCE9D6),
            onTertiaryContainer = Color(0xFF7A3E00),
            background = Color(0xFFF3F1EC),
            onBackground = Color(0xFF17191C),
            surface = Color(0xFFF3F1EC),
            onSurface = Color(0xFF17191C),
            surfaceVariant = Color(0xFFEEF1F0),
            onSurfaceVariant = Color(0xFF5B6066),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFFAF9F6),
            surfaceContainer = Color(0xFFF7F6F2),
            surfaceContainerHigh = Color.White,
            surfaceContainerHighest = Color(0xFFEEF1F0),
            outline = Color(0xFFC5CBCA),
            outlineVariant = Color(0xFFECEEED),
            error = Color(0xFFB44A00),
            onError = Color.White,
            inverseSurface = Color(0xFF17191C),
            inverseOnSurface = Color(0xFFF3F1EC),
            inversePrimary = Color(0xFF6FC2B8),
        )
    } else {
        darkColorScheme(
            primary = Color(0xFF6FC2B8),
            onPrimary = Color(0xFF00201D),
            primaryContainer = Color(0xFF1D3A37),
            onPrimaryContainer = Color(0xFFB8E6E0),
            secondary = Color(0xFFA3A9AE),
            onSecondary = Color(0xFF17191C),
            secondaryContainer = Color(0xFF1D3A37),
            onSecondaryContainer = Color(0xFFB8E6E0),
            tertiary = Color(0xFFFFB77A),
            tertiaryContainer = Color(0xFF4A2B10),
            onTertiaryContainer = Color(0xFFFFDCC2),
            background = Color(0xFF121416),
            onBackground = Color(0xFFECEDEA),
            surface = Color(0xFF121416),
            onSurface = Color(0xFFECEDEA),
            surfaceVariant = Color(0xFF2C3035),
            onSurfaceVariant = Color(0xFFA3A9AE),
            surfaceContainerLowest = Color(0xFF1E2124),
            surfaceContainerLow = Color(0xFF1A1D1F),
            surfaceContainer = Color(0xFF1E2124),
            surfaceContainerHigh = Color(0xFF25292C),
            surfaceContainerHighest = Color(0xFF2C3035),
            outline = Color(0xFF4A5054),
            outlineVariant = Color(0xFF2C3035),
            error = Color(0xFFFFA266),
            onError = Color(0xFF3A1A00),
            inverseSurface = Color(0xFFECEDEA),
            inverseOnSurface = Color(0xFF17191C),
            inversePrimary = Color(0xFF0E6E66),
        )
    }

private fun sg(weight: Int) = Font(R.font.space_grotesk_variable, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
private fun inter(weight: Int) = Font(R.font.inter_variable, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** Space Grotesk for headings and big numbers, Inter for everything else, as on the design page. */
val SpaceGrotesk = FontFamily(sg(500), sg(600), sg(700))
val Inter = FontFamily(inter(400), inter(500), inter(600), inter(700))

private val PurrTypography = Typography().let { t ->
    fun TextStyle.i() = copy(fontFamily = Inter)
    t.copy(
        displaySmall = t.displaySmall.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold),
        headlineLarge = t.headlineLarge.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold),
        headlineMedium = t.headlineMedium.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 36.sp),
        headlineSmall = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
        titleLarge = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
        titleMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp),
        titleSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
        bodyLarge = TextStyle(fontFamily = Inter, fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontFamily = Inter, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 17.sp),
        labelLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        labelMedium = t.labelMedium.i().copy(fontWeight = FontWeight.SemiBold),
        labelSmall = t.labelSmall.i(),
        displayLarge = t.displayLarge.copy(fontFamily = SpaceGrotesk),
        displayMedium = t.displayMedium.copy(fontFamily = SpaceGrotesk),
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
    tertiaryContainer = a(tertiaryContainer),
    onTertiaryContainer = a(onTertiaryContainer),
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
