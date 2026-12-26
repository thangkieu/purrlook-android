package com.thangkieu.purrlook.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.thangkieu.purrlook.core.Backup
import com.thangkieu.purrlook.core.RemovedCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * The files of your own covers: copies kept inside Purr Widgets, apart from the albums' photos. They leave the phone
 * only in the backups you make, in Google Drive (locked) or as a file. Android's own backup holds 25 MB per app and
 * stops when there is more, so they stay out of that: the videos by their folder, the stills by the rules in res/xml.
 */
object CoverFiles {
    private const val LONGEST = 2048

    /** The photo, or the still picture of a video. */
    fun still(context: Context, id: String) = File(stills(context), "$id.jpg")
    fun video(context: Context, id: String) = File(videos(context), "$id.mp4")

    fun stills(context: Context) = File(context.filesDir, "covers")
    fun videos(context: Context) = File(context.noBackupFilesDir, "covers")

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

    /** Covers you removed that can still be brought back. Their files go once that has passed, or on the next start. */
    val removed = mutableStateListOf<RemovedCover>()

    /** The covers that going back to before a restore still needs. */
    private fun held(context: Context): List<String> =
        Restore.held(context).filter { it.startsWith(Backup.COVERS) }.map { it.removePrefix(Backup.COVERS).substringBefore('.') }

    /**
     * Deletes the files of the covers you removed for good. One that a restore has just brought back, or that going back
     * to before a restore needs, keeps its files.
     */
    suspend fun forget(context: Context) = Restore.one {
        val gone = removed.toList()
        withContext(Dispatchers.IO) {
            val kept = Store.get(context).covers.list.map { it.id } + held(context)
            gone.forEach { if (it.ref.id !in kept) delete(context, it.ref.id) }
        }
        removed.removeAll(gone)
    }

    /**
     * Once each start: drops covers whose picture is gone, which is how they come back from Android's own backup, and
     * deletes files no cover uses. New files are left alone, since a cover may be on its way in.
     */
    suspend fun tidy(context: Context) = Restore.one {
        withContext(Dispatchers.IO) {
            val covers = Store.get(context).covers.list
            if (covers.any { !still(context, it.id).exists() }) Store.update(context) { s ->
                s.copy(covers = s.covers.only(s.covers.list.map { it.id }.filter { still(context, it).exists() }.toSet()))
            }
            val kept = Store.get(context).covers.list.map { it.id } + removed.map { it.ref.id } + held(context)
            val old = System.currentTimeMillis() - 60 * 60 * 1000L
            for (dir in listOf(stills(context), videos(context))) dir.listFiles()?.forEach {
                if (it.name.substringBefore('.') !in kept && it.lastModified() < old) it.delete()
            }
        }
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
