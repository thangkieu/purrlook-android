package com.thangkieu.purrlook.data

import android.content.Context
import com.thangkieu.purrlook.core.Backup
import com.thangkieu.purrlook.widgets.Widgets
import com.thangkieu.purrlook.work.Kind
import com.thangkieu.purrlook.work.LunarCalendarWorker
import com.thangkieu.purrlook.work.Refresh
import com.thangkieu.purrlook.work.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Puts a backup, whose photos and covers are already on the phone, in place of what Purr Widgets has now. */
object Restore {
    const val DONE = "Restored. Your LTA key isn't in the backup, so add it again if this phone doesn't have it. To undo this, use Go back below."

    private val lock = Mutex()

    /** One backup or restore at a time, whether it's Google Drive or a file. */
    suspend fun <T> one(work: suspend () -> T): T = lock.withLock { work() }

    private val back = MutableStateFlow<Backup?>(null)
    /** What Go back would bring back, or null when there is nothing to go back to. */
    val goesBackTo: StateFlow<Backup?> = back

    /** Kept out of Android's own backup, because the photos the copies need may not be on the next phone. */
    private fun copies(context: Context) = SafetyCopies(File(context.noBackupFilesDir, "before-restore"))

    suspend fun load(context: Context) = withContext(Dispatchers.IO) { back.value = copies(context).newest()?.second }

    /** The photos and covers that Go back still needs, named as in [Backup.files]. Don't delete their files. */
    fun held(context: Context): Set<String> = copies(context).held()

    /** What to say after a restore. Files that weren't in the backup are left out of the albums and covers. */
    fun done(context: Context, backup: Backup): String {
        val missing = (backup.files - BackupFiles.of(context).present(backup)).size
        return if (missing == 0) DONE else "$DONE ${if (missing == 1) "1 photo or video was" else "$missing photos and videos were"} missing from the backup."
    }

    /** Replaces what's here with [backup], after keeping a copy of it for Go back. */
    suspend fun apply(context: Context, backup: Backup) {
        val now = here(context)
        val before = now.files + held(context)
        withContext(Dispatchers.IO) {
            try {
                copies(context).add(now)
            } catch (e: IOException) {
                throw BackupProblem("This phone couldn't keep a copy to go back to, so nothing was restored. Free up some space and try again.")
            }
        }
        replace(context, backup, before)
    }

    /** Brings back what was here before the last restore. Doing it again goes back to before the one before that. */
    suspend fun goBack(context: Context) {
        val (file, backup) = withContext(Dispatchers.IO) { copies(context).newest() } ?: throw BackupProblem("There's nothing to go back to.")
        val before = here(context).files + held(context)
        replace(context, backup, before) { file.delete() }
    }

    private suspend fun here(context: Context): Backup =
        BackupFiles.of(context).backup(Store.get(context), DriveBackup.install(context), System.currentTimeMillis())

    /** [before] are the files that were in use until now; those that nothing uses any more are deleted. */
    private suspend fun replace(context: Context, backup: Backup, before: Set<String>, then: () -> Unit = {}) {
        val files = BackupFiles.of(context)
        val have = files.present(backup)
        Store.update(context) { backup.over(it, have) }
        withContext(Dispatchers.IO) {
            then()
            (before - here(context).files - held(context)).forEach { files.at(it).delete() }
        }
        load(context)
        Widgets.restyle(context)
        Widgets.redraw(context)
        Widgets.redrawPhotos(context)
        Reminders.schedule(context)
        LunarCalendarWorker.now(context)
        Refresh.now(context, Kind.All)
    }
}
