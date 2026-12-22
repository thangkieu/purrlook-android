package com.thangkieu.purrlook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.R

/** About a fifth of the screen, like Purrdo's home cover, but a little lower so lists start sooner. */
@Composable
fun coverHeight() = (LocalConfiguration.current.screenHeightDp * .18f).dp.coerceIn(84.dp, 200.dp)

/**
 * The Purr suite's painted cover: a pastel sky, a sun, two hills and the cat peeking over them,
 * drawn the same way as Purrdo's. [night] paints the night sky with a moon and stars (Lịch âm).
 */
@Composable
fun PurrCover(modifier: Modifier = Modifier, night: Boolean = false, overlay: @Composable BoxScope.() -> Unit = {}) {
    val dark = LocalDark.current || night
    Box(modifier.fillMaxWidth().height(coverHeight()).clip(MaterialTheme.shapes.large)) {
        Canvas(Modifier.fillMaxSize()) {
            val sky = if (dark) listOf(Color(0xFF30354E), Color(0xFF66556C)) else listOf(Pastel.Sky, Pastel.Lavender, Pastel.Peach)
            drawRect(Brush.verticalGradient(sky))
            val w = size.width
            val h = size.height
            if (night) {
                val star = Color(0xFFF4EBD0)
                listOf(.17f to .2f, .31f to .35f, .56f to .16f, .92f to .27f, .44f to .48f).forEach { (x, y) ->
                    drawCircle(star, 1.6.dp.toPx(), Offset(w * x, h * y))
                }
                val moon = Offset(w * .74f, h * .32f)
                drawCircle(star, h * .15f, moon)
                drawCircle(Color(0xFF3A3B58), h * .135f, moon + Offset(h * .06f, -h * .04f))
            } else {
                drawCircle(if (dark) Color(0xFFF4EBD0) else Pastel.Butter, h * .16f, Offset(w * .74f, h * .29f))
            }
            drawCircle(if (dark) Color(0xFF434A60) else Pastel.Neutral, w * .76f, Offset(w * .82f, h * .59f + w * .76f))
            drawCircle(if (dark) Color(0xFF284445) else Pastel.Sage, w, Offset(w * .1f, h * .63f + w))
        }
        Image(
            painterResource(R.drawable.ic_cat_calm_peek),
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxHeight(.71f),
            alignment = Alignment.BottomCenter,
        )
        overlay()
    }
}
