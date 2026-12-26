package com.thangkieu.purrlook.data

import android.content.Context
import com.thangkieu.purrlook.core.Backup
import com.thangkieu.purrlook.widgets.Widgets
import com.thangkieu.purrlook.work.Kind
import com.thangkieu.purrlook.work.LunarCalendarWorker
import com.thangkieu.purrlook.work.Refresh
import com.thangkieu.purrlook.work.Reminders
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Puts a backup, whose photos and covers are already on the phone, in place of what Purr Widgets has now. */
object Restore {
    const val DONE = "Restored. Your LTA key isn't in the backup, so add it again if this phone doesn't have it."

    private val lock = Mutex()

    /** One backup or restore at a time, whether it's Google Drive or a file. */
    suspend fun <T> one(work: suspend () -> T): T = lock.withLock { work() }

    suspend fun apply(context: Context, backup: Backup) {
        val have = BackupFiles.of(context).present(backup)
        var before = emptySet<String>()
        var covers = emptySet<String>()
        val after = Store.update(context) { s ->
            before = s.albums.flatMap { it.photos }.toSet()
            covers = s.covers.list.map { it.id }.toSet()
            backup.over(s, have)
        }
        Photos.delete(context, before - after.albums.flatMap { it.photos }.toSet())
        (covers - after.covers.list.map { it.id }.toSet()).forEach { CoverFiles.delete(context, it) }
        Widgets.restyle(context)
        Widgets.redraw(context)
        Widgets.redrawPhotos(context)
        Reminders.schedule(context)
        LunarCalendarWorker.now(context)
        Refresh.now(context, Kind.All)
    }
}
