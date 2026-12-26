package com.thangkieu.purrlook.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.CoverRef
import com.thangkieu.purrlook.core.Covers
import com.thangkieu.purrlook.core.frame
import com.thangkieu.purrlook.data.CoverFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** Your cover on show: its picture (a video's still), its video if it is one, and the shade words on it need. */
class CoverLook(val ref: CoverRef, val image: ImageBitmap, val shade: Float, val video: File?, val clock: CoverClock)

/** [ready] is false only until your cover has been read, so the app doesn't flash the painted one first. */
class CoverLoad(val ready: Boolean, val look: CoverLook? = null)

/**
 * What every tab's cover needs to know. [resting] is true while something lies over the tabs, and stops a video.
 * [open] shows your covers.
 */
class CoverShow(val load: CoverLoad, val resting: Boolean, val open: () -> Unit)

val LocalCover = compositionLocalOf { CoverShow(CoverLoad(true), resting = true) {} }

/** False while a tab is sliding in or out, so the tabs' two videos never play at once. */
val LocalTabSettled = compositionLocalOf { true }

@Composable
fun rememberCoverLoad(s: AppState?): State<CoverLoad> {
    val context = LocalContext.current
    val aspect = (LocalConfiguration.current.screenWidthDp - 32) / coverHeight().value
    return produceState(CoverLoad(false), s == null, s?.cover) {
        if (s == null) return@produceState
        val old = value.look
        value = CoverLoad(
            true,
            s.cover?.let { ref ->
                val same = old?.takeIf { it.ref.id == ref.id }
                val image = same?.image ?: CoverFiles.load(CoverFiles.still(context, ref.id)) ?: return@let null
                withContext(Dispatchers.Default) {
                    CoverLook(
                        ref, image, Covers.shadeNeeded(shownPixels(image, ref, aspect)),
                        CoverFiles.video(context, ref.id).takeIf { it.exists() },
                        same?.clock ?: CoverClock(),
                    )
                }
            },
        )
    }
}

/** A small copy of the part of the picture the cover shows. */
private fun shownPixels(image: ImageBitmap, ref: CoverRef, aspect: Float): IntArray {
    val src = image.asAndroidBitmap()
    val f = ref.frame(src.width, src.height, aspect, 1f)
    val k = src.width / f.width
    val w = (aspect * k).roundToInt().coerceIn(1, src.width)
    val h = k.roundToInt().coerceIn(1, src.height)
    var small = Bitmap.createBitmap(src, (-f.left * k).roundToInt().coerceIn(0, src.width - w), (-f.top * k).roundToInt().coerceIn(0, src.height - h), w, h)
    // Halving on the way down averages the pixels, so a sharp photo isn't judged by a few of them.
    while (small.width > 80 && small.height > 40) small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
    small = Bitmap.createScaledBitmap(small, 40, 16, true)
    return IntArray(40 * 16).also { small.getPixels(it, 0, 40, 0, 0, 40, 16) }
}

/** Draws a cover filling this area, placed as [ref] says. */
fun DrawScope.drawCover(image: ImageBitmap, ref: CoverRef, alpha: Float = 1f) {
    val f = ref.frame(image.width, image.height, size.width, size.height)
    drawImage(
        image,
        dstOffset = IntOffset(f.left.roundToInt(), f.top.roundToInt()),
        dstSize = IntSize(f.width.roundToInt(), f.height.roundToInt()),
        alpha = alpha,
        filterQuality = FilterQuality.Medium,
    )
}

/** Your photo or video, filling the cover. [shaded] darkens its left side, for the words Lịch âm puts there. */
@Composable
fun OwnCover(look: CoverLook, play: Boolean, shaded: Boolean) {
    Box(Modifier.fillMaxSize()) {
        if (look.video != null) {
            val player = remember(look.video) { CoverPlayer(look.video, look.clock) }
            val still by animateFloatAsState(if (player.showing) 0f else 1f, tween(300), label = "coverStill")
            CoverVideoLayer(player, look.ref, look.image.width, look.image.height, play)
            Canvas(Modifier.fillMaxSize()) { if (still > 0f) drawCover(look.image, look.ref, still) }
        } else {
            Canvas(Modifier.fillMaxSize()) { drawCover(look.image, look.ref) }
        }
        if (shaded) {
            Canvas(Modifier.fillMaxSize()) { drawRect(coverShade(look.shade)) }
        }
    }
}

private fun coverShade(need: Float): Brush {
    val shade = Color(Covers.SHADE_R, Covers.SHADE_G, Covers.SHADE_B)
    return Brush.horizontalGradient(0f to shade.copy(alpha = need), 0.5f to shade.copy(alpha = need), 1f to shade.copy(alpha = 0f))
}
