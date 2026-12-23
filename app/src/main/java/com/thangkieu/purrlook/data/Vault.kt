package com.thangkieu.purrlook.data

import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backup
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** A file in the backup folder. Two files may share a name, so each has its own id. */
data class VaultFile(val id: String, val name: String, val createdAt: String = "")

/** Where backups are kept: Purrlook's own folder in Google Drive, or a pretend one in tests. */
interface Vault {
    suspend fun list(): List<VaultFile>
    suspend fun text(id: String): String
    suspend fun download(id: String, to: File)
    suspend fun put(name: String, type: String, bytes: ByteArray)
    suspend fun delete(id: String)
}

/** A problem to show as it is. */
class BackupProblem(message: String) : IOException(message)

/** A backup as text, the same in Google Drive and in a backup file. */
object BackupJson {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun write(backup: Backup): ByteArray = json.encodeToString(Backup.serializer(), backup).encodeToByteArray()

    fun read(text: String): Backup {
        val backup = try {
            json.decodeFromString(Backup.serializer(), text)
        } catch (e: IllegalArgumentException) {
            // SerializationException is one of these.
            throw BackupProblem("This version of Purrlook can't read the backup. Update Purrlook and try again.")
        }
        if (backup.version > Backup.VERSION) throw BackupProblem("The backup was made by a newer Purrlook. Update Purrlook and try again.")
        return backup
    }
}

/** The steps of a backup and a restore, apart from Android so they can be tested. */
class BackupSteps(private val vault: Vault, private val photos: File) {
    /** The newest backup in the folder, or null when there is none. */
    suspend fun latest(files: List<VaultFile>? = null): Backup? {
        val file = manifests(files ?: vault.list()).firstOrNull() ?: return null
        return BackupJson.read(vault.text(file.id))
    }

    /**
     * Saves [state] and the photos Drive doesn't have yet. Returns null when saved, or the backup already
     * there when another install made it and [replace] is off. The old backup goes only once the new one is in.
     */
    suspend fun save(state: AppState, install: String, now: Long, replace: Boolean): Backup? {
        val before = vault.list()
        if (!replace) latest(before)?.takeIf { it.install != install }?.let { return it }
        val backup = Backup.of(state, install, now)
        val there = before.map { it.name }.toSet()
        for (name in backup.photos - there) {
            val f = File(photos, name)
            if (f.exists()) vault.put(name, "image/jpeg", f.readBytes())
        }
        vault.put(MANIFEST, "application/json", BackupJson.write(backup))
        // Tidying up can wait for the next backup if it fails.
        val old = before.filter { it.name == MANIFEST || it.name !in backup.photos }
        for (f in old) runCatching { vault.delete(f.id) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        return null
    }

    /**
     * Fetches the newest backup's photos, then returns it. Nothing on the phone changes until every photo
     * is here; a photo that never reached Drive is skipped.
     */
    suspend fun fetch(): Backup {
        val files = vault.list()
        val backup = latest(files) ?: throw BackupProblem("There's no Purrlook backup in this Google account.")
        val byName = files.associateBy { it.name }
        photos.mkdirs()
        for (name in backup.photos) {
            val to = File(photos, name)
            val from = byName[name] ?: continue
            if (to.exists()) continue
            val part = File(photos, "$name.part")
            try {
                vault.download(from.id, part)
                if (!part.renameTo(to)) throw IOException("Couldn't save a photo")
            } finally {
                part.delete()
            }
        }
        return backup
    }

    private fun manifests(files: List<VaultFile>) = files.filter { it.name == MANIFEST }.sortedByDescending { it.createdAt }

    companion object {
        const val MANIFEST = "purrlook-backup.json"
    }
}
