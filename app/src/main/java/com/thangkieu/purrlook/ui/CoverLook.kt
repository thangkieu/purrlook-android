package com.thangkieu.purrlook.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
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

/**
 * Your cover on show, with everything worked out from it once: a blurred copy, the app colour and the shade its words
 * need. For a video, [image] is its still.
 */
class CoverLook(val ref: CoverRef, val image: ImageBitmap, val blurred: ImageBitmap, val seed: Int, val shade: Float, val video: File?)

/** [ready] is false only until your cover has been read, so the app doesn't flash the painted one first. */
class CoverLoad(val ready: Boolean, val look: CoverLook? = null)

@Composable
fun rememberCoverLoad(s: AppState?): State<CoverLoad> {
    val context = LocalContext.current
    return produceState(CoverLoad(false), s == null, s?.covers?.shown) {
        if (s == null) return@produceState
        val old = value.look
        value = CoverLoad(
            true,
            s.covers.shown?.let { ref ->
                val same = old?.takeIf { it.ref.id == ref.id }
                val image = same?.image ?: CoverFiles.load(CoverFiles.still(context, ref.id)) ?: return@let null
                withContext(Dispatchers.Default) {
                    val px = shownPixels(image, ref)
                    CoverLook(
                        ref, image, same?.blurred ?: softCopy(image), seedFromPixels(px), Covers.shadeNeeded(px),
                        CoverFiles.video(context, ref.id).takeIf { it.exists() },
                    )
                }
            },
        )
    }
}

/** A 26 by 26 copy of the part of the picture the cover shows. */
private fun shownPixels(image: ImageBitmap, ref: CoverRef): IntArray {
    val n = 26
    val src = image.asAndroidBitmap()
    val f = ref.frame(src.width, src.height, n.toFloat(), n.toFloat())
    val k = src.width / f.width
    val side = (n * k).roundToInt().coerceIn(1, minOf(src.width, src.height))
    val left = (-f.left * k).roundToInt().coerceIn(0, src.width - side)
    val top = (-f.top * k).roundToInt().coerceIn(0, src.height - side)
    val part = Bitmap.createBitmap(src, left, top, side, side)
    // Halving on the way down averages the pixels, so a sharp photo isn't judged by a few of them.
    var small = part
    while (small.width > n * 2) small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
    small = Bitmap.createScaledBitmap(small, n, n, true)
    return IntArray(n * n).also { small.getPixels(it, 0, n, 0, 0, n, n) }
}

/** A small, very soft copy of the photo. Stretched over the screen, it is the light the photo throws on the page. */
private fun softCopy(photo: ImageBitmap): ImageBitmap {
    var small = photo.asAndroidBitmap()
    while (small.width > 128 && small.height > 128) small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
    val w = 64
    val h = 64
    small = Bitmap.createScaledBitmap(small, w, h, true)
    val px = IntArray(w * h)
    small.getPixels(px, 0, w, 0, 0, w, h)
    repeat(3) {
        boxBlur(px, w, h, 5, horizontal = true)
        boxBlur(px, w, h, 5, horizontal = false)
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(px, 0, w, 0, 0, w, h)
    return out.asImageBitmap()
}

private fun boxBlur(px: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
    val lines = if (horizontal) h else w
    val len = if (horizontal) w else h
    val buf = IntArray(len)
    val n = 2 * r + 1
    for (line in 0 until lines) {
        fun at(i: Int): Int {
            val c = i.coerceIn(0, len - 1)
            return if (horizontal) px[line * w + c] else px[c * w + line]
        }
        var rs = 0
        var gs = 0
        var bs = 0
        for (i in -r..r) {
            val c = at(i)
            rs += (c shr 16) and 0xFF
            gs += (c shr 8) and 0xFF
            bs += c and 0xFF
        }
        for (i in 0 until len) {
            buf[i] = (0xFF shl 24) or ((rs / n) shl 16) or ((gs / n) shl 8) or (bs / n)
            val add = at(i + r + 1)
            val sub = at(i - r)
            rs += ((add shr 16) and 0xFF) - ((sub shr 16) and 0xFF)
            gs += ((add shr 8) and 0xFF) - ((sub shr 8) and 0xFF)
            bs += (add and 0xFF) - (sub and 0xFF)
        }
        for (i in 0 until len) {
            if (horizontal) px[line * w + i] = buf[i] else px[i * w + line] = buf[i]
        }
    }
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
