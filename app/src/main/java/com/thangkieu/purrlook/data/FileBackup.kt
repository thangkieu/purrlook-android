package com.thangkieu.purrlook.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.thangkieu.purrlook.core.Backup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/** What the backup file part of Settings shows. */
data class FileStatus(
    val busy: String? = null,
    val note: String? = null,
    /** What the file you picked holds, while Settings asks whether to import it. */
    val picked: Backup? = null,
)

/** Export to and import from a zip file you pick. It runs in the background, so closing Settings doesn't stop it. */
object FileBackup {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val now = MutableStateFlow(FileStatus())
    val status: StateFlow<FileStatus> = now

    fun export(context: Context, to: Uri) = run("Exporting…", "The backup file couldn't be saved. Try another place.") {
        val app = context.applicationContext
        try {
            val out = app.contentResolver.openOutputStream(to, "wt") ?: throw IOException("No file")
            out.use { ZipBackup.write(Store.get(app), DriveBackup.install(app), System.currentTimeMillis(), BackupFiles.of(app), it) }
        } catch (e: Exception) {
            // Don't leave half a backup that looks like a whole one.
            runCatching { DocumentsContract.deleteDocument(app.contentResolver, to) }
            throw e
        }
        "Exported."
    }

    private fun work(context: Context) = File(context.cacheDir, "import")

    /** Reads the file you picked, without changing anything yet. */
    fun open(context: Context, from: Uri) {
        val app = context.applicationContext
        var backup: Backup? = null
        run("Reading the backup file…", "The backup file couldn't be read. It may be damaged, or the phone may be full.", picked = { backup }) {
            val work = work(app).apply { deleteRecursively(); mkdirs() }
            try {
                val input = app.contentResolver.openInputStream(from) ?: throw IOException("No file")
                backup = input.use { ZipBackup.read(it, work) }
            } catch (e: Exception) {
                work.deleteRecursively()
                throw e
            }
            null
        }
    }

    /** You said yes: puts the backup you picked in place of what's here. */
    fun import(context: Context) {
        val app = context.applicationContext
        val backup = now.value.picked ?: return
        run("Importing…", "The backup couldn't be imported. Check that the phone has some free space.") {
            try {
                ZipBackup.place(backup, work(app), BackupFiles.of(app))
                Restore.apply(app, backup)
            } finally {
                work(app).deleteRecursively()
            }
            Restore.done(app, backup)
        }
    }

    fun dismiss(context: Context) {
        now.update { it.copy(picked = null) }
        val app = context.applicationContext
        scope.launch { if (now.value.busy == null) work(app).deleteRecursively() }
    }

    /** Brings back what was here before the last restore. */
    fun goBack(context: Context) = run("Going back…", "Purr Widgets couldn't go back. Try again.") {
        Restore.goBack(context.applicationContext)
        "Back to what you had before the restore."
    }

    private fun run(doing: String, failed: String, picked: () -> Backup? = { null }, work: suspend () -> String?) {
        if (now.value.busy != null) return
        now.value = FileStatus(busy = doing)
        scope.launch {
            val note = try {
                Restore.one(work)
            } catch (e: BackupProblem) {
                e.message
            } catch (e: Exception) {
                failed
            }
            now.value = FileStatus(note = note, picked = picked())
        }
    }
}
