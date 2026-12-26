package com.thangkieu.purrlook.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** A colour from lightness (0 to 1), strength (0 to about 0.3) and hue in degrees, even to the eye across hues. */
fun oklch(l: Float, c: Float, hue: Float): Color {
    val r = hue * PI.toFloat() / 180f
    return Color(l, c * cos(r), c * sin(r), 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}

private fun Color.hueAndChroma(): Pair<Float, Float> {
    val lab = convert(ColorSpaces.Oklab)
    val hue = (atan2(lab.blue, lab.green) * 180f / PI.toFloat() + 360f) % 360f
    return hue to hypot(lab.green, lab.blue)
}

/** The bright accent for a colour: same hue, light enough to stand out on a dark picture. */
fun glowOf(c: Color): Color {
    val (h, chroma) = c.hueAndChroma()
    return oklch(0.82f, (chroma * 1.25f).coerceIn(0.03f, 0.13f), h)
}

/** Nearly black with a hint of the accent's hue, for the shade behind words on the picture. */
fun shadeOf(accent: Color): Color = oklch(0.15f, 0.022f, accent.hueAndChroma().first)

/** The app colour a photo asks for: its strongest hue, or a quiet grey when the photo has hardly any colour. */
fun seedFromPixels(px: IntArray): Int {
    if (px.isEmpty()) return oklch(0.5f, 0.02f, 250f).toArgb()
    val bins = FloatArray(24)
    var total = 0f
    for (p in px) {
        val (h, c) = Color(p).hueAndChroma()
        total += c
        bins[(h / 15f).toInt() % 24] += c.pow(1.5f)
    }
    val best = bins.indices.maxBy { bins[it] + 0.6f * (bins[(it + 1) % 24] + bins[(it + 23) % 24]) }
    val chroma = if (total / px.size < 0.012f) 0.02f else 0.11f
    return oklch(0.5f, chroma, best * 15f + 7f).toArgb()
}
