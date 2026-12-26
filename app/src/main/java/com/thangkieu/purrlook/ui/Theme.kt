
package com.thangkieu.purrlook.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.thangkieu.purrlook.R

/** Purr Widgets' green, taken from the app icon (Jay's pick, Dec 22). */
const val SEED = 0xFF355D43.toInt()

/** The Purr suite's soft pastels, shared with Purrdo and Purr Journal. */
object Pastel {
    val Sage = Color(0xFFD8E6D6)
    val Butter = Color(0xFFF7E1A0)
    val Peach = Color(0xFFF8D3C0)
    val Lavender = Color(0xFFDDD7F0)
    val Sky = Color(0xFFCDDEEE)
    val Neutral = Color(0xFFEBE4E0)
}

/**
 * The Purr suite's base (Purr Journal and Purrdo): a warm off-white ground, white cards, ink #33292B,
 * with Purr Widgets' own icon green as the one accent. Dark keeps the suite's blue-grey night.
 */
fun purrColorScheme(@Suppress("UNUSED_PARAMETER") seedArgb: Int, dark: Boolean): ColorScheme =
    if (!dark) {
        lightColorScheme(
            primary = Color(0xFF355D43),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFDCE8DF),
            onPrimaryContainer = Color(0xFF1E3C29),
            secondary = Color(0xFF5F5255),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFDCE8DF),
            onSecondaryContainer = Color(0xFF1E3C29),
            tertiary = Color(0xFFA9432A),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFF8D3C0),
            onTertiaryContainer = Color(0xFF6E2512),
            // Lavender haze (Jay's pick, Dec 22): sets the white cards apart from the page.
            background = Color(0xFFEFECF5),
            onBackground = Color(0xFF33292B),
            surface = Color(0xFFEFECF5),
            onSurface = Color(0xFF33292B),
            surfaceVariant = Color(0xFFEBE6E8),
            onSurfaceVariant = Color(0xFF5F5255),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF1EEF0),
            surfaceContainer = Color(0xFFEBE6E8),
            surfaceContainerHigh = Color.White,
            surfaceContainerHighest = Color(0xFFE2DCDE),
            outline = Color(0xFFC7BFC1),
            outlineVariant = Color(0xFFE7E2E4),
            error = Color(0xFFA9432A),
            onError = Color.White,
            inverseSurface = Color(0xFF33292B),
            inverseOnSurface = Color(0xFFEFECF5),
            inversePrimary = Color(0xFF9CC7A8),
        )
    } else {
        darkColorScheme(
            primary = Color(0xFF9CC7A8),
            onPrimary = Color(0xFF0E2717),
            primaryContainer = Color(0xFF284433),
            onPrimaryContainer = Color(0xFFCFE6D5),
            secondary = Color(0xFFA8A196),
            onSecondary = Color(0xFF111619),
            secondaryContainer = Color(0xFF284433),
            onSecondaryContainer = Color(0xFFCFE6D5),
            tertiary = Color(0xFFF2A88F),
            onTertiary = Color(0xFF3A1206),
            tertiaryContainer = Color(0xFF5A2A1C),
            onTertiaryContainer = Color(0xFFFFDBCF),
            background = Color(0xFF111619),
            onBackground = Color(0xFFEDE8DF),
            surface = Color(0xFF111619),
            onSurface = Color(0xFFEDE8DF),
            surfaceVariant = Color(0xFF232E34),
            onSurfaceVariant = Color(0xFFA8A196),
            surfaceContainerLowest = Color(0xFF181F23),
            surfaceContainerLow = Color(0xFF1D262B),
            surfaceContainer = Color(0xFF232E34),
            surfaceContainerHigh = Color(0xFF2B3840),
            surfaceContainerHighest = Color(0xFF2B3840),
            outline = Color(0xFF475158),
            outlineVariant = Color(0xFF2E383E),
            error = Color(0xFFF2A88F),
            onError = Color(0xFF3A1206),
            inverseSurface = Color(0xFFEDE8DF),
            inverseOnSurface = Color(0xFF111619),
            inversePrimary = Color(0xFF355D43),
        )
    }

/**
 * Fixed-weight copies of the suite's fonts, one file per weight. Android doesn't reliably pick a weight
 * out of a single variable font file, which left bold text looking regular on a real phone.
 */
val Nunito = FontFamily(
    Font(R.font.nunito_w600, FontWeight.SemiBold),
    Font(R.font.nunito_w700, FontWeight.Bold),
    Font(R.font.nunito_w800, FontWeight.ExtraBold),
)
val BeVietnamPro = FontFamily(
    Font(R.font.be_vietnam_pro_w400, FontWeight.Normal),
    Font(R.font.be_vietnam_pro_w500, FontWeight.Medium),
    Font(R.font.be_vietnam_pro_w600, FontWeight.SemiBold),
    Font(R.font.be_vietnam_pro_w700, FontWeight.Bold),
)

/** Nunito for titles and numbers, Be Vietnam Pro for everything you read, like Purrdo and Purr Journal. */
private val PurrTypography = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold),
        displayMedium = t.displayMedium.copy(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold),
        displaySmall = t.displaySmall.copy(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold),
        headlineLarge = t.headlineLarge.copy(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold),
        headlineMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 36.sp),
        headlineSmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 30.sp),
        titleLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 27.sp),
        titleMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp),
        titleSmall = TextStyle(fontFamily = BeVietnamPro, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
        bodyLarge = TextStyle(fontFamily = BeVietnamPro, fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontFamily = BeVietnamPro, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = BeVietnamPro, fontSize = 12.sp, lineHeight = 17.sp),
        labelLarge = TextStyle(fontFamily = BeVietnamPro, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        labelMedium = TextStyle(fontFamily = BeVietnamPro, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
        labelSmall = TextStyle(fontFamily = BeVietnamPro, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp),
    )
}

/** The suite's corners: 8, 12, 16, 22 and 28 dp. Cards use large (22). */
private val PurrShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** The same scheme with its accent and grounds taken from a photo, mixed the way Purrdo mixes them. */
private fun ColorScheme.matching(seedArgb: Int, dark: Boolean): ColorScheme {
    val seed = Color(seedArgb)
    val white = Color.White
    return if (!dark) {
        val black = Color(0xFF0B1418)
        copy(
            primary = seed,
            primaryContainer = lerp(seed, white, 0.80f),
            onPrimaryContainer = lerp(seed, black, 0.55f),
            secondaryContainer = lerp(seed, white, 0.86f),
            onSecondaryContainer = lerp(seed, black, 0.6f),
            background = lerp(seed, white, 0.95f),
            surface = lerp(seed, white, 0.95f),
            inversePrimary = lerp(seed, white, 0.55f),
        )
    } else {
        val black = shadeOf(seed)
        copy(
            primary = glowOf(seed),
            onPrimary = lerp(seed, black, 0.70f),
            primaryContainer = lerp(seed, black, 0.40f),
            onPrimaryContainer = lerp(seed, white, 0.85f),
            secondaryContainer = lerp(seed, black, 0.55f),
            onSecondaryContainer = lerp(seed, white, 0.85f),
            background = lerp(seed, black, 0.88f),
            surface = lerp(seed, black, 0.88f),
            inversePrimary = seed,
        )
    }
}

/** Switching theme eases the colours over about 400 ms instead of snapping. */
@Composable
private fun ColorScheme.animated(): ColorScheme = copy(
    primary = a(primary),
    onPrimary = a(onPrimary),
    primaryContainer = a(primaryContainer),
    onPrimaryContainer = a(onPrimaryContainer),
    secondary = a(secondary),
    tertiary = a(tertiary),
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
fun PurrlookTheme(dark: Boolean, photoSeed: Int? = null, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = purrColorScheme(SEED, dark).let { if (photoSeed == null) it else it.matching(photoSeed, dark) }.animated(), typography = PurrTypography, shapes = PurrShapes, content = content)
    }
}

/** The draft's price colours: green for rising, the suite's rust for falling. */
val Up = Color(0xFF2F6B3F)
val Down = Color(0xFFA9432A)
val UpDark = Color(0xFF8FD3A2)
val DownDark = Color(0xFFFF9F7F)

/** Rust, the suite's colour for Arr and for "Đổi ›" on Lịch âm. */
@Composable
fun rust(): Color = if (LocalDark.current) Color(0xFFFF9F7F) else Color(0xFFA9432A)

private val PastelLight = listOf(Pastel.Sage, Pastel.Sky, Pastel.Butter, Pastel.Lavender, Pastel.Peach)
private val PastelDark = listOf(Color(0xFF243A30), Color(0xFF253444), Color(0xFF3E3722), Color(0xFF2F2B44), Color(0xFF3F2C24))

/** The pastel card colours in turn (sage, sky, butter, lavender, peach), dimmed in dark. */
@Composable
fun pastel(i: Int): Color = (if (LocalDark.current) PastelDark else PastelLight)[Math.floorMod(i, PastelLight.size)]

/** One named pastel, dimmed in dark: 0 sage, 1 sky, 2 butter, 3 lavender, 4 peach. */
@Composable
fun butter(): Color = pastel(2)

@Composable
fun changeColor(direction: Int): Color {
    val dark = LocalDark.current
    return when (direction) {
        1 -> if (dark) UpDark else Up
        -1 -> if (dark) DownDark else Down
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
