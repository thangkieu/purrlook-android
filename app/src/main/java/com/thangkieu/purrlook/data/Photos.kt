package com.thangkieu.purrlook.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/** Keeps a smaller copy of each photo you pick, so widgets stay fast and don't depend on the original. */
object Photos {
    private const val MAX_SIDE = 1600

    fun dir(context: Context): File = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(context: Context, name: String): File = File(dir(context), name)

    /** Copies the picked photos and returns the new file names. Photos that can't be read are skipped. */
    suspend fun import(context: Context, uris: List<Uri>): List<String> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            try {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val scale = MAX_SIDE.toFloat() / max(w, h)
                    if (scale < 1f) decoder.setTargetSize((w * scale).roundToInt(), (h * scale).roundToInt())
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
                val name = UUID.randomUUID().toString() + ".jpg"
                file(context, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                bitmap.recycle()
                name
            } catch (e: Exception) {
                null
            }
        }
    }

    /** Deletes the copies of photos no album uses any more. Those that going back to before a restore needs stay until then. */
    fun delete(context: Context, names: Collection<String>) {
        (names - Restore.held(context)).forEach { file(context, it).delete() }
    }

    /** Loads a photo no bigger than [maxSide] pixels on its long side. */
    fun load(context: Context, name: String, maxSide: Int): Bitmap? {
        val f = file(context, name)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val scale = maxSide.toFloat() / max(decoded.width, decoded.height)
        if (scale >= 1f) return decoded
        val scaled = Bitmap.createScaledBitmap(decoded, (decoded.width * scale).roundToInt(), (decoded.height * scale).roundToInt(), true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    /**
     * Loads a photo for a widget of [boxW] x [boxH] pixels, small enough that the whole album can take turns.
     * Photos are stored as JPEG, which has no see-through parts, so 2 bytes a pixel is enough.
     */
    fun loadForWidget(context: Context, name: String, boxW: Int, boxH: Int, fill: Boolean): Bitmap? {
        val f = file(context, name)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        val (w, h) = com.thangkieu.purrlook.core.Slides.fit(bounds.outWidth, bounds.outHeight, boxW, boxH, fill)
        if (w <= 0 || h <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeFile(f.path, options) ?: return null
        if (decoded.width <= w && decoded.height <= h) return decoded
        val scaled = Bitmap.createScaledBitmap(decoded, w, h, true)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    /** The home screen apps on this phone: they draw the widgets, so they need to read the widget's photos. */
    fun homeApps(context: Context): List<String> {
        val home = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
        @Suppress("DEPRECATION")
        return context.packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.distinct()
    }

    /** A link to one photo that only the given apps may read, or null if the photo is gone. */
    fun shareWith(context: Context, name: String, apps: List<String>): Uri? {
        val f = file(context, name)
        if (!f.exists()) return null
        val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".photos", f)
        apps.forEach { context.grantUriPermission(it, uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        return uri
    }
}
