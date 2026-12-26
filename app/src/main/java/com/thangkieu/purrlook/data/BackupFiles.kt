package com.thangkieu.purrlook.data

import android.content.Context
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backup
import java.io.File
import java.io.IOException

/** Where the files that go with a backup live on the phone: album photos, and the stills and videos of covers. */
class BackupFiles(private val photos: File, private val stills: File, private val videos: File) {

    /** The place of [name], one of [Backup.files]. */
    fun at(name: String): File = when {
        !name.startsWith(Backup.COVERS) -> File(photos, name)
        name.endsWith(".mp4") -> File(videos, name.removePrefix(Backup.COVERS))
        else -> File(stills, name.removePrefix(Backup.COVERS))
    }

    fun has(name: String) = at(name).exists()

    /** Which of the backup's files are on the phone. */
    fun present(b: Backup): Set<String> = b.files.filter(::has).toSet()

    /** A backup of [s] that names the covers whose pictures are really here, and which of them are videos. */
    fun backup(s: AppState, install: String, now: Long): Backup {
        val covers = s.covers.only(s.covers.list.map { it.id }.filter { has(Backup.coverStill(it)) }.toSet())
        return Backup.of(s.copy(covers = covers), install, now, covers.list.map { it.id }.filter { has(Backup.coverVideo(it)) })
    }

    /** Puts a file in its place in one go, so one that is cut off never looks whole. [write] fills it. */
    fun add(name: String, write: (File) -> Unit) {
        val to = at(name)
        to.parentFile?.mkdirs()
        val part = File(to.path + ".part")
        try {
            write(part)
            if (!part.renameTo(to)) throw IOException("Couldn't save a file")
        } finally {
            part.delete()
        }
    }

    companion object {
        fun of(context: Context) = BackupFiles(Photos.dir(context), CoverFiles.stills(context), CoverFiles.videos(context))
    }
}
