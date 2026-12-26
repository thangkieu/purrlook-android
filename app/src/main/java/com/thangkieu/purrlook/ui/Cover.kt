package com.thangkieu.purrlook.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
 * The cover at the top of a tab: your own photo or video, or the painted one until you pick any. Tap it for your
 * covers. [overlay] is drawn on top. A video rests while the cover is scrolled away ([inView] false).
 */
@Composable
fun PurrCover(modifier: Modifier = Modifier, night: Boolean = false, peek: Boolean = false, inView: Boolean = true, overlay: (@Composable BoxScope.() -> Unit)? = null) {
    val cover = LocalCover.current
    val play = inView && !cover.resting && LocalTabSettled.current
    Box(
        modifier.fillMaxWidth().height(coverHeight()).clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClickLabel = "Change the cover", onClick = cover.open),
    ) {
        // The new cover fades in over the old one, which stays put until it is covered.
        if (cover.load.ready) AnimatedContent(
            cover.load.look,
            transitionSpec = { fadeIn(tween(400)) togetherWith ExitTransition.KeepUntilTransitionsFinished },
            contentKey = { it?.ref?.id },
            label = "cover",
        ) { look ->
            val settled = transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
            if (look == null) PaintedCover(night, peek) else OwnCover(look, play && settled, shaded = overlay != null)
        }
        overlay?.invoke(this)
    }
}

/**
 * The Purr suite's painted cover: a pastel sky, a sun, two hills and the cat peeking over them,
 * drawn the same way as Purrdo's. [night] paints the night sky with a moon and stars (Lịch âm).
 */
@Composable
private fun PaintedCover(night: Boolean, peek: Boolean) {
    val dark = LocalDark.current || night
    // As drafted: the cat blinks (a quick squeeze) every few seconds, peeks up while a refresh runs,
    // and on the night cover the stars twinkle. Android's Remove animations setting stops all three.
    val loop = rememberInfiniteTransition(label = "cover")
    val blink by loop.animateFloat(
        1f, 1f,
        infiniteRepeatable(keyframes {
            durationMillis = 4000
            1f at 3700
            0.86f at 3800
            1f at 3900
        }),
        label = "blink",
    )
    val twinkle by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "twinkle")
    val rise by animateDpAsState(if (peek) (-10).dp else 0.dp, spring(dampingRatio = 0.6f, stiffness = 300f), label = "peek")
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val sky = if (dark) listOf(Color(0xFF30354E), Color(0xFF66556C)) else listOf(Pastel.Sky, Pastel.Lavender, Pastel.Peach)
            drawRect(Brush.verticalGradient(sky))
            val w = size.width
            val h = size.height
            if (night) {
                val star = Color(0xFFF4EBD0)
                listOf(.17f to .2f, .31f to .35f, .56f to .16f, .92f to .27f, .44f to .48f).forEachIndexed { i, (x, y) ->
                    // Neighbouring stars twinkle out of step.
                    val a = if (i % 2 == 0) twinkle else 1f - twinkle
                    drawCircle(star.copy(alpha = 0.25f + 0.75f * a), 1.6.dp.toPx(), Offset(w * x, h * y))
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
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxHeight(.71f)
                .offset(y = rise)
                .graphicsLayer {
                    scaleY = blink
                    transformOrigin = TransformOrigin(0.5f, 1f)
                },
            alignment = Alignment.BottomCenter,
        )
    }
}
