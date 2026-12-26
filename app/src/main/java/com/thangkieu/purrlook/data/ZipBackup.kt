package com.thangkieu.purrlook.data

import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backup
import com.thangkieu.purrlook.core.Covers
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A backup as one zip file: purrlook-backup.json, then each photo under photos/ and each cover under covers/. Apart from Android so it can be tested. */
object ZipBackup {
    private const val FOLDER = "photos/"
    private const val MAX_JSON = 10L * 1024 * 1024
    /** Purr Widgets' own copies are well under 2 MB each. */
    private const val MAX_PHOTO = 25L * 1024 * 1024
    /** A cover video is about 15 MB at most, a little more on phones whose encoder is less exact. */
    private const val MAX_VIDEO = 100L * 1024 * 1024

    fun write(state: AppState, install: String, now: Long, phone: BackupFiles, to: OutputStream) {
        val all = phone.backup(state, install, now)
        // Only photos that are really here are listed, so a listed photo missing from the zip means it was cut short.
        val backup = all.copy(albums = all.albums.map { a ->
            a.copy(photos = a.photos.filter { Backup.isPhotoName(it) && phone.has(it) })
        })
        ZipOutputStream(to.buffered()).use { zip ->
            // Photos and videos hardly get smaller.
            zip.setLevel(Deflater.BEST_SPEED)
            zip.putNextEntry(ZipEntry(BackupSteps.MANIFEST))
            zip.write(BackupJson.write(backup))
            zip.closeEntry()
            for (name in backup.files) {
                zip.putNextEntry(ZipEntry(entryName(name)))
                phone.at(name).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Covers already have their folder in the name. */
    private fun entryName(name: String) = if (name.startsWith(Backup.COVERS)) name else FOLDER + name

    /** The name in [Backup.files] for an entry of the zip, or null for anything Purr Widgets doesn't put there. */
    private fun fileName(entry: String): String? {
        val photo = entry.removePrefix(FOLDER)
        val cover = entry.removePrefix(Backup.COVERS)
        return when {
            photo != entry -> photo.takeIf(Backup::isPhotoName)
            cover != entry -> entry.takeIf { Covers.isId(cover.substringBeforeLast('.')) && cover.substringAfterLast('.') in setOf("jpg", "mp4") }
            else -> null
        }
    }

    /**
     * Reads a zip into [work], an empty folder, and checks that it is complete. Nothing on the phone changes until
     * [place]. Any other file in the zip is ignored.
     */
    fun read(from: InputStream, work: File): Backup {
        var backup: Backup? = null
        ZipInputStream(from.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (name == BackupSteps.MANIFEST) {
                    val out = java.io.ByteArrayOutputStream()
                    copy(zip, out, MAX_JSON)
                    backup = BackupJson.read(out.toByteArray().decodeToString())
                } else fileName(name)?.let { file ->
                    val to = File(work, file)
                    to.parentFile?.mkdirs()
                    to.outputStream().use { copy(zip, it, if (file.endsWith(".mp4")) MAX_VIDEO else MAX_PHOTO) }
                }
            }
        }
        val b = backup ?: throw BackupProblem("This isn't a Purr Widgets backup file.")
        if (b.files.any { !File(work, it).exists() }) throw BackupProblem("This backup file is incomplete: some photos or videos are missing.")
        return b
    }

    /** Moves the files of [b], which [read] left in [work], into place on the [phone]. */
    fun place(b: Backup, work: File, phone: BackupFiles) {
        for (name in b.files) {
            if (phone.has(name)) continue
            val from = File(work, name)
            // Moved rather than copied where the phone can, so big videos don't need their space twice.
            phone.add(name) { part -> if (!from.renameTo(part)) from.copyTo(part, overwrite = true) }
        }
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
