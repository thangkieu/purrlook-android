package com.thangkieu.purrlook.data

import com.thangkieu.purrlook.core.Backup
import java.io.File

/**
 * What Purr Widgets had before each of your last restores. "Go back" takes the newest one, so restoring twice in a row
 * still leads back to where you began. A copy only names its photos and covers: their files stay on the phone for as
 * long as a copy does. Apart from Android so it can be tested.
 */
class SafetyCopies(private val folder: File) {
    /** The newest first, with the backup in each. One that can't be read is left out. */
    fun all(): List<Pair<File, Backup>> = files().mapNotNull { f ->
        runCatching { f to BackupJson.read(f.readText()) }.getOrNull()
    }

    fun newest(): Pair<File, Backup>? = all().firstOrNull()

    /** Every file a copy still needs, named as in [Backup.files]. */
    fun held(): Set<String> = all().flatMap { it.second.files }.toSet()

    /** Keeps [backup], and drops the oldest copies so only the last [KEEP] stay. */
    fun add(backup: Backup) {
        folder.mkdirs()
        val last = files().firstOrNull()?.let(::timeOf) ?: 0
        val file = File(folder, "before-restore-${maxOf(backup.madeAt, last + 1)}.json")
        val part = File(file.path + ".part")
        try {
            part.writeBytes(BackupJson.write(backup))
            if (!part.renameTo(file)) throw java.io.IOException("Couldn't keep ${file.name}")
        } finally {
            part.delete()
        }
        files().drop(KEEP).forEach { it.delete() }
    }

    private fun files(): List<File> = folder.listFiles().orEmpty().filter { NAME.matches(it.name) }.sortedByDescending(::timeOf)

    private fun timeOf(f: File): Long = NAME.matchEntire(f.name)?.groupValues?.get(1)?.toLongOrNull() ?: 0

    companion object {
        const val KEEP = 5
        private val NAME = Regex("before-restore-(\\d{1,18})\\.json")
    }
}
