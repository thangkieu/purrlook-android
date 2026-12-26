package com.thangkieu.purrlook.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/** What the backup file part of Settings shows. */
data class FileStatus(val busy: String? = null, val note: String? = null)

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

    fun import(context: Context, from: Uri) = run("Importing…", "The backup file couldn't be read. It may be damaged.") {
        val app = context.applicationContext
        val work = File(app.cacheDir, "import").apply { deleteRecursively(); mkdirs() }
        try {
            val input = app.contentResolver.openInputStream(from) ?: throw IOException("No file")
            val backup = input.use { ZipBackup.read(it, work, BackupFiles.of(app)) }
            Restore.apply(app, backup)
        } finally {
            work.deleteRecursively()
        }
        Restore.DONE
    }

    private fun run(doing: String, failed: String, work: suspend () -> String) {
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
            now.value = FileStatus(note = note)
        }
    }
}
