package com.thangkieu.purrlook.data

import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backup
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** A file in the backup folder. Two files may share a name, so each has its own id. */
data class VaultFile(val id: String, val name: String, val createdAt: String = "")

/** Where backups are kept: Purr Widgets' own folder in Google Drive, or a pretend one in tests. */
interface Vault {
    suspend fun list(): List<VaultFile>
    suspend fun get(id: String): ByteArray
    suspend fun put(name: String, type: String, bytes: ByteArray)
    suspend fun delete(id: String)
}

/** A problem to show as it is. */
class BackupProblem(message: String) : IOException(message)

/** A backup as text, the same in Google Drive (once unlocked) and in a backup file. */
object BackupJson {
    internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun write(backup: Backup): ByteArray = json.encodeToString(Backup.serializer(), backup).encodeToByteArray()

    fun read(text: String): Backup {
        val backup = try {
            json.decodeFromString(Backup.serializer(), text)
        } catch (e: IllegalArgumentException) {
            // SerializationException is one of these.
            throw BackupProblem("This version of Purr Widgets can't read the backup. Update Purr Widgets and try again.")
        }
        if (backup.version > Backup.VERSION) throw BackupProblem("The backup was made by a newer version of Purr Widgets. Update Purr Widgets and try again.")
        return backup
    }
}

/** The steps of a Google Drive backup and restore, apart from Android so they can be tested. */
class BackupSteps(private val vault: Vault, private val photos: File) {

    /** The newest backup in the folder, still locked, or null when there is none. */
    suspend fun latest(files: List<VaultFile>? = null): Sealed? {
        val file = (files ?: vault.list()).filter { it.name == SEALED }.maxByOrNull { it.createdAt } ?: return null
        val sealed = try {
            BackupJson.json.decodeFromString(Sealed.serializer(), vault.get(file.id).decodeToString())
        } catch (e: IllegalArgumentException) {
            throw BackupProblem("This version of Purr Widgets can't read the backup. Update Purr Widgets and try again.")
        }
        if (sealed.format > Sealed.FORMAT) throw BackupProblem("The backup was made by a newer version of Purr Widgets. Update Purr Widgets and try again.")
        return sealed
    }

    /**
     * Saves [state] and the photos Drive doesn't have yet, all locked with [lock]. Returns null when saved,
     * or the backup already there when another install made it and [replace] is off. The old backup goes
     * only once the new one is in, so a new password that fails halfway leaves the old backup whole.
     */
    suspend fun save(state: AppState, install: String, now: Long, lock: Lock, replace: Boolean): Sealed? {
        val before = vault.list()
        if (!replace) latest(before)?.takeIf { it.install != install }?.let { return it }
        val backup = Backup.of(state, install, now)
        val there = before.map { it.name }.toSet()
        val wanted = backup.photos.associateBy { photoName(lock, it) }
        for ((remote, name) in wanted) {
            val f = File(photos, name)
            if (remote !in there && f.exists()) vault.put(remote, BINARY, lock.close(f.readBytes(), remote))
        }
        val sealed = BackupJson.json.encodeToString(Sealed.serializer(), Sealed.of(backup, lock))
        vault.put(SEALED, "application/json", sealed.encodeToByteArray())
        // Tidying up can wait for the next backup if it fails.
        for (f in before.filter { it.name !in wanted }) {
            runCatching { vault.delete(f.id) }.onFailure { if (it is CancellationException) throw it }
        }
        return null
    }

    /**
     * Unlocks [sealed] and fetches its photos, then returns it. Nothing Purr Widgets shows changes until every
     * photo is here; a photo that never reached Drive is skipped. Throws [WrongPassword] before fetching any.
     */
    suspend fun fetch(sealed: Sealed, lock: Lock): Backup {
        val backup = sealed.open(lock)
        val byName = vault.list().associateBy { it.name }
        photos.mkdirs()
        for (name in backup.photos) {
            val to = File(photos, name)
            val remote = photoName(lock, name)
            val from = byName[remote] ?: continue
            if (to.exists()) continue
            val plain = try {
                lock.open(vault.get(from.id), remote)
            } catch (e: WrongPassword) {
                throw BackupProblem("A photo in the backup is damaged, so nothing was restored.")
            }
            val part = File(photos, "$name.part")
            try {
                part.writeBytes(plain)
                if (!part.renameTo(to)) throw IOException("Couldn't save a photo")
            } finally {
                part.delete()
            }
        }
        return backup
    }

    private fun photoName(lock: Lock, name: String) = "${lock.tag}.$name"

    companion object {
        /** The backup inside an exported zip. */
        const val MANIFEST = "purrlook-backup.json"
        /** The locked backup in Google Drive. */
        const val SEALED = "purrlook-backup.locked"
        private const val BINARY = "application/octet-stream"
    }
}
