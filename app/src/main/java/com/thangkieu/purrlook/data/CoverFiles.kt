package com.thangkieu.purrlook.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * The files of your own covers: copies kept inside Purr Widgets, never uploaded. They have their own folder, apart
 * from the albums' photos, so restoring a backup or emptying an album never touches them.
 */
object CoverFiles {
    private const val LONGEST = 2048

    /** The photo, or the still picture of a video. */
    fun still(context: Context, id: String) = File(File(context.filesDir, "covers"), "$id.jpg")

    // Outside Android's own backup: it holds 25 MB per app, and a few videos would push your settings out of it.
    fun video(context: Context, id: String) = File(File(context.noBackupFilesDir, "covers"), "$id.mp4")

    /** One you have just picked, waiting while you place it. */
    fun pendingStill(context: Context) = File(context.noBackupFilesDir, "cover_new.jpg")
    fun pendingVideo(context: Context) = File(context.noBackupFilesDir, "cover_new.mp4")

    /** Gets a picked photo ready and leaves it waiting. Returns false if it can't be read. */
    suspend fun importPending(context: Context, uri: Uri): Boolean = copyIn(context, uri, pendingStill(context)).also {
        // It takes the place of a video that was waiting.
        if (it) pendingVideo(context).delete()
    }

    /** Copies a picked photo straight in, for when several are picked at once. */
    suspend fun import(context: Context, uri: Uri, id: String): Boolean = copyIn(context, uri, still(context, id))

    private suspend fun copyIn(context: Context, uri: Uri, target: File): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > LONGEST) {
                    val f = LONGEST.toFloat() / longest
                    decoder.setTargetSize((info.size.width * f).toInt().coerceAtLeast(1), (info.size.height * f).toInt().coerceAtLeast(1))
                }
            }
            target.parentFile?.mkdirs()
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bitmap.recycle()
            true
        }.getOrDefault(false)
    }

    /** Keeps the one that was waiting, as [id], with its video if it has one. */
    suspend fun commitPending(context: Context, id: String): Boolean = withContext(Dispatchers.IO) {
        val waiting = pendingStill(context)
        if (!waiting.exists()) return@withContext false
        val video = pendingVideo(context)
        if (video.exists() && !move(video, video(context, id))) return@withContext false
        move(waiting, still(context, id))
    }

    private fun move(from: File, to: File): Boolean {
        to.parentFile?.mkdirs()
        return from.renameTo(to)
    }

    /** Deletes a cover, with its video if it has one. */
    fun delete(context: Context, id: String) {
        still(context, id).delete()
        video(context, id).delete()
    }

    fun dropPending(context: Context) {
        pendingStill(context).delete()
        pendingVideo(context).delete()
    }

    /** Reads a still. With [small], a much smaller copy for the tiles. */
    suspend fun load(file: File, small: Boolean = false): ImageBitmap? = withContext(Dispatchers.IO) {
        val opts = BitmapFactory.Options().apply { if (small) inSampleSize = 4 }
        if (!file.exists()) null else runCatching { BitmapFactory.decodeFile(file.path, opts)?.asImageBitmap() }.getOrNull()
    }
}
