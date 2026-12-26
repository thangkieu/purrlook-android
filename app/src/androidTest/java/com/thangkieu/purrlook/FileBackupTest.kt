package com.thangkieu.purrlook

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.purrlook.core.Album
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.CoverRef
import com.thangkieu.purrlook.core.CoverSettings
import com.thangkieu.purrlook.core.Watchlist
import com.thangkieu.purrlook.data.CoverFiles
import com.thangkieu.purrlook.data.FileBackup
import com.thangkieu.purrlook.data.Photos
import com.thangkieu.purrlook.data.Restore
import com.thangkieu.purrlook.data.Store
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Exports the app's real data to a zip on the phone, changes it, and imports it back. */
class FileBackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private suspend fun note() = withTimeout(30_000) { FileBackup.status.first { it.busy == null && it.note != null }.note }

    @Test fun exportThenImportBringsEverythingBack() = runBlocking {
        val before = Store.get(context)
        val zip = File(context.cacheDir, "test-backup.zip")
        val photo = Photos.file(context, "zip-test.jpg")
        val newer = Photos.file(context, "zip-newer.jpg")
        try {
            // Other tests leave places and buses behind, which the backup's contents would list.
            Store.update(context) { AppState() }
            photo.writeText("a photo")
            CoverFiles.still(context, "zip1").apply { parentFile?.mkdirs() }.writeText("a still")
            CoverFiles.video(context, "zip1").apply { parentFile?.mkdirs() }.writeText("a video")
            Store.update(context) { it.copy(covers = CoverSettings(listOf(CoverRef("zip1", zoom = 2f)), dim = 0.4f)) }
            Store.update(context) { it.copy(watchlists = listOf(Watchlist("z", "Zip", listOf("VOO"))), albums = listOf(Album("fav", "Favourites", listOf(photo.name))), ltaKey = "k1") }
            FileBackup.export(context, Uri.fromFile(zip))
            assertEquals("Exported.", note())

            photo.delete()
            CoverFiles.delete(context, "zip1")
            CoverFiles.still(context, "zip2").writeText("added later")
            Store.update(context) { it.copy(covers = CoverSettings(listOf(CoverRef("zip2")))) }
            newer.writeText("added later")
            Store.update(context) { it.copy(watchlists = listOf(Watchlist("y", "Other")), albums = listOf(Album("fav", "Favourites", listOf(newer.name))), ltaKey = "k2") }
            FileBackup.open(context, Uri.fromFile(zip))
            val picked = withTimeout(30_000) { FileBackup.status.first { it.picked != null }.picked!! }
            assertEquals("1 watchlist (1 stock), 1 photo, 1 cover", picked.contents())
            // Nothing has changed yet.
            assertEquals("Other", Store.get(context).watchlists.single().name)
            FileBackup.import(context)
            assertEquals(Restore.DONE, note())

            val after = Store.get(context)
            assertEquals("Zip", after.watchlists.single().name)
            assertEquals(listOf(photo.name), after.albums.single().photos)
            assertEquals("k2", after.ltaKey)
            assertEquals("a photo", photo.readText())
            assertEquals(CoverSettings(listOf(CoverRef("zip1", zoom = 2f)), dim = 0.4f), after.covers)
            assertEquals("a still", CoverFiles.still(context, "zip1").readText())
            assertEquals("a video", CoverFiles.video(context, "zip1").readText())

            // What was here before is kept, files included, until Go back brings it back.
            assertTrue(newer.exists())
            assertTrue(CoverFiles.still(context, "zip2").exists())
            assertEquals("Other", Restore.goesBackTo.value!!.watchlists.single().name)
            Photos.delete(context, listOf(newer.name))
            assertTrue(newer.exists())
            FileBackup.goBack(context)
            assertEquals("Back to what you had before the restore.", note())
            val back = Store.get(context)
            assertEquals("Other", back.watchlists.single().name)
            assertEquals(listOf(newer.name), back.albums.single().photos)
            assertEquals("zip2", back.covers.list.single().id)
            assertFalse(photo.exists())
            assertFalse(CoverFiles.still(context, "zip1").exists())
        } finally {
            Store.update(context) { before }
            listOf(zip, photo, newer).forEach { it.delete() }
            listOf("zip1", "zip2").forEach { CoverFiles.delete(context, it) }
        }
    }
}
