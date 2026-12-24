package com.thangkieu.purrlook.data

import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backup
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A backup as one zip file: purrlook-backup.json, then each photo under photos/. Apart from Android so it can be tested. */
object ZipBackup {
    private const val FOLDER = "photos/"
    private const val MAX_JSON = 10L * 1024 * 1024
    /** Purr Widgets' own copies are well under 2 MB each. */
    private const val MAX_PHOTO = 25L * 1024 * 1024

    fun write(state: AppState, install: String, now: Long, photos: File, to: OutputStream) {
        val all = Backup.of(state, install, now)
        // Only photos that are really here are listed, so a listed photo missing from the zip means it was cut short.
        val backup = all.copy(albums = all.albums.map { a ->
            a.copy(photos = a.photos.filter { Backup.isPhotoName(it) && File(photos, it).exists() })
        })
        ZipOutputStream(to.buffered()).use { zip ->
            // Photos are JPEG, which hardly gets smaller.
            zip.setLevel(Deflater.BEST_SPEED)
            zip.putNextEntry(ZipEntry(BackupSteps.MANIFEST))
            zip.write(BackupJson.write(backup))
            zip.closeEntry()
            for (name in backup.photos) {
                zip.putNextEntry(ZipEntry(FOLDER + name))
                File(photos, name).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Reads a zip into [work], an empty folder, and moves its photos into [photos] only once the whole
     * zip has been read and is complete. Any other file in the zip is ignored.
     */
    fun read(from: InputStream, work: File, photos: File): Backup {
        var backup: Backup? = null
        ZipInputStream(from.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (name == BackupSteps.MANIFEST) {
                    val out = java.io.ByteArrayOutputStream()
                    copy(zip, out, MAX_JSON)
                    backup = BackupJson.read(out.toByteArray().decodeToString())
                } else if (name.startsWith(FOLDER) && Backup.isPhotoName(name.removePrefix(FOLDER))) {
                    File(work, name.removePrefix(FOLDER)).outputStream().use { copy(zip, it, MAX_PHOTO) }
                }
            }
        }
        val b = backup ?: throw BackupProblem("This isn't a Purr Widgets backup file.")
        if (b.photos.any { !File(work, it).exists() }) throw BackupProblem("This backup file is incomplete: some photos are missing.")
        photos.mkdirs()
        for (name in b.photos) {
            val to = File(photos, name)
            if (to.exists()) continue
            val part = File(photos, "$name.part")
            try {
                File(work, name).copyTo(part, overwrite = true)
                if (!part.renameTo(to)) throw IOException("Couldn't save a photo")
            } finally {
                part.delete()
            }
        }
        return b
    }

    private fun copy(from: InputStream, to: OutputStream, max: Long) {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = from.read(buffer)
            if (n < 0) return
            total += n
            if (total > max) throw BackupProblem("This backup file has something too big in it.")
            to.write(buffer, 0, n)
        }
    }
}
