package com.thangkieu.purrlook.data

import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backup
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A file in the backup folder. Two files may share a name, so each has its own id. [labels] can be read without the
 * password. They say which phone made the file; files in the folder of versions up to 1.3 have none.
 */
data class VaultFile(val id: String, val name: String, val createdAt: String = "", val labels: Map<String, String> = emptyMap())

/**
 * A backup you can choose to restore. [device] is the name of the phone that made it, or null when that isn't known.
 * [here] means this phone made it, and [old] that it is in the hidden folder of versions up to 1.3.
 */
data class Choice(val id: String, val madeAt: Long, val device: String?, val here: Boolean, val old: Boolean = false)

/** Whose Google account it is. Either may be empty when Google doesn't say. */
data class Account(val name: String, val email: String)

/** Where backups are kept: Purr Widgets' folder in Google Drive, or a pretend one in tests. */
interface Vault {
    suspend fun list(): List<VaultFile>
    suspend fun get(id: String): ByteArray
    suspend fun put(name: String, type: String, bytes: ByteArray, labels: Map<String, String> = emptyMap())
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

/**
 * The steps of a Google Drive backup and restore, apart from Android so they can be tested. Each phone, known by its
 * [install] and shown as [device], keeps backups and files of its own, and only ever deletes those. [old] reads the
 * hidden folder of versions up to 1.3, where files have no labels.
 */
class BackupSteps(
    private val vault: Vault,
    private val phone: BackupFiles,
    private val install: String,
    private val device: String = "",
    private val old: Boolean = false,
) {
    /** The backups of every phone, newest first. */
    suspend fun choices(): List<Choice> = backups(vault.list()).map {
        Choice(
            it.id,
            it.labels[MADE_AT]?.toLongOrNull() ?: runCatching { Instant.parse(it.createdAt).toEpochMilli() }.getOrDefault(0),
            it.labels[DEVICE]?.ifBlank { null }, it.mine, old,
        )
    }

    /** Downloads one backup, still locked. */
    suspend fun read(choice: Choice): Sealed = read(choice.id) ?: throw BackupProblem("This backup is damaged and can't be read. Choose another one.")

    /** Empties the folder, other phones' backups too. The backups go first, so one that's cut off halfway never leaves a backup without its photos. */
    suspend fun clear() {
        val files = vault.list()
        for (f in files.sortedBy { !isBackup(it) }) vault.delete(f.id)
    }

    private val VaultFile.mine get() = labels[INSTALL] == install

    private fun isBackup(f: VaultFile) = if (old) f.name == OLD_NAME else f.labels[KIND] == BACKUP

    private fun backups(files: List<VaultFile>) = files.filter(::isBackup).sortedByDescending { it.createdAt }

    /** Null when the file isn't a backup Purr Widgets can make sense of. */
    private suspend fun read(id: String): Sealed? {
        val sealed = try {
            BackupJson.json.decodeFromString(Sealed.serializer(), vault.get(id).decodeToString())
        } catch (e: IllegalArgumentException) {
            return null
        }
        if (sealed.format > Sealed.FORMAT) throw BackupProblem("The backup was made by a newer version of Purr Widgets. Update Purr Widgets and try again.")
        return sealed
    }

    /**
     * Saves [state], and the photos and covers this phone hasn't sent yet, all locked with [lock]. Returns how many
     * backups this phone has there now. Its newest [KEEP] stay, as long as [lock] opens them: a new password drops the
     * ones it locked with the old one. Old ones go only once the new one is in, so a save that fails halfway leaves
     * them whole. Other phones' backups are never touched.
     */
    suspend fun save(state: AppState, now: Long, lock: Lock): Int {
        val before = vault.list().filter { it.mine }
        val backup = phone.backup(state, install, now)
        val there = before.map { it.name }.toSet()
        val wanted = backup.files.associateBy { remoteName(lock, it) }
        val labels = mapOf(INSTALL to install, DEVICE to labelFor(device))
        for ((remote, name) in wanted) {
            // One at a time, so at most one video is in memory. One that got there before a save was cut off isn't sent again.
            if (remote !in there && phone.has(name)) vault.put(remote, BINARY, lock.close(phone.at(name).readBytes(), remote), labels)
        }
        val sealed = BackupJson.json.encodeToString(Sealed.serializer(), Sealed.of(backup, lock))
        vault.put(fileName(now), BINARY, sealed.encodeToByteArray(), labels + mapOf(KIND to BACKUP, MADE_AT to now.toString()))
        // Tidying up can wait for the next backup if it fails.
        return try {
            tidy(before, wanted.keys, lock)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            backups(before).size + 1
        }
    }

    /**
     * Deletes all of [before], this phone's files, but its [KEEP] - 1 newest backups and the files that they or the new
     * one use. Returns how many backups are left with the new one.
     */
    private suspend fun tidy(before: List<VaultFile>, wanted: Set<String>, lock: Lock): Int {
        val ids = mutableSetOf<String>()
        val names = wanted.toMutableSet()
        for (file in backups(before)) {
            if (ids.size == KEEP - 1) break
            // One that this password can't open, or that's damaged, isn't worth keeping. No connection isn't a reason to drop one.
            val old = try {
                read(file.id)?.takeIf { it.fits(lock) }?.open(lock)
            } catch (e: WrongPassword) {
                null
            } catch (e: BackupProblem) {
                null
            } ?: continue
            ids += file.id
            old.files.forEach { names += remoteName(lock, it) }
        }
        // The backups go first, so one that's cut off halfway never leaves a backup without its photos.
        for (f in before.sortedBy { !isBackup(it) }) if (f.id !in ids && f.name !in names) vault.delete(f.id)
        return ids.size + 1
    }

    /**
     * Unlocks [sealed] and fetches its photos and covers, then returns it. Nothing Purr Widgets shows changes until
     * every file is here; one that isn't in Drive is skipped. Throws [WrongPassword] before fetching any.
     */
    suspend fun fetch(sealed: Sealed, lock: Lock): Backup {
        val backup = sealed.open(lock)
        // Two phones with one password can each have sent the same photo. The one from the backup's own phone comes first.
        val byName = vault.list().sortedBy { it.labels[INSTALL] == sealed.install }.associateBy { it.name }
        for (name in backup.files) {
            val remote = remoteName(lock, name)
            val from = byName[remote] ?: continue
            if (phone.has(name)) continue
            val plain = try {
                lock.open(vault.get(from.id), remote)
            } catch (e: WrongPassword) {
                throw BackupProblem("A photo or video in the backup is damaged, so nothing was restored.")
            }
            try {
                phone.add(name) { it.writeBytes(plain) }
            } catch (e: IOException) {
                throw BackupProblem("The photos and videos don't fit on this phone, so nothing was restored. Free up some space and try again.")
            }
        }
        return backup
    }

    private fun remoteName(lock: Lock, name: String) = "${lock.tag}.$name"

    companion object {
        /** The backup inside an exported zip. */
        const val MANIFEST = "purrlook-backup.json"
        /** What versions up to 1.3 called every backup in their hidden folder. */
        const val OLD_NAME = "purrlook-backup.locked"
        /** How many backups each phone keeps in Google Drive. */
        const val KEEP = 5
        private const val BINARY = "application/octet-stream"

        private const val KIND = "kind"
        private const val BACKUP = "backup"
        private const val INSTALL = "install"
        private const val DEVICE = "device"
        private const val MADE_AT = "madeAt"

        /** "purr-widgets-backup-2026-12-26-2130.locked", since you can see the folder. */
        internal fun fileName(at: Long, zone: ZoneId = ZoneId.systemDefault()): String =
            "purr-widgets-backup-" + DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", Locale.ROOT).format(Instant.ofEpochMilli(at).atZone(zone)) + ".locked"

        /** Drive takes at most 124 bytes for a label and its value together. This cuts without splitting a letter in two. */
        internal fun labelFor(name: String): String {
            var end = name.length
            while (name.substring(0, end).encodeToByteArray().size > 100) end = name.offsetByCodePoints(end, -1)
            return name.substring(0, end)
        }
    }
}
