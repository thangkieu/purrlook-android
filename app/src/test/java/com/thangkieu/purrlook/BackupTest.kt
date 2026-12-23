package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.Album
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backup
import com.thangkieu.purrlook.core.Pet
import com.thangkieu.purrlook.core.Place
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.core.Watchlist
import com.thangkieu.purrlook.data.BackupProblem
import com.thangkieu.purrlook.data.BackupSteps
import com.thangkieu.purrlook.data.Drive
import com.thangkieu.purrlook.data.HttpException
import com.thangkieu.purrlook.data.Vault
import com.thangkieu.purrlook.data.VaultFile
import com.thangkieu.purrlook.data.ZipBackup
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class BackupTest {
    @get:Rule val tmp = TemporaryFolder()

    private class Pretend : Vault {
        val files = linkedMapOf<String, Pair<VaultFile, ByteArray>>()
        var failOn: String? = null
        private var n = 0
        override suspend fun list() = files.values.map { it.first }
        override suspend fun text(id: String) = files.getValue(id).second.decodeToString()
        override suspend fun download(id: String, to: File) {
            if (files.getValue(id).first.name == failOn) throw IOException("cut off")
            to.writeBytes(files.getValue(id).second)
        }
        override suspend fun put(name: String, type: String, bytes: ByteArray) {
            if (name == failOn) throw IOException("cut off")
            n++
            files["f$n"] = VaultFile("f$n", name, "2026-12-23T00:00:%02dZ".format(n)) to bytes
        }
        override suspend fun delete(id: String) { files.remove(id) }
        fun names() = files.values.map { it.first.name }.sorted()
    }

    private val state = AppState(
        watchlists = listOf(Watchlist("a", "US", listOf("VOO"))),
        ltaKey = "secret-key",
        nearLat = 1.3, nearLon = 103.8,
        places = listOf(Place("p", "Home")),
        albums = listOf(Album("fav", "Favourites", listOf("one.jpg", "two.jpg"))),
        pets = mapOf(Species.Cat to Pet(Species.Cat, "Mimi", careDays = 9)),
        widgetAlbum = mapOf(4 to "fav"),
    )

    private fun phone(vararg photos: String): File = tmp.newFolder().also { d -> photos.forEach { File(d, it).writeText("photo $it") } }

    @Test fun aNewPhoneGetsEverythingBackButTheKeyAndWidgets() = runBlocking {
        val vault = Pretend()
        assertNull(BackupSteps(vault, phone("one.jpg", "two.jpg")).save(state, "old", 5, replace = false))
        val saved = vault.files.values.single { it.first.name == BackupSteps.MANIFEST }.second.decodeToString()
        assertFalse(saved.contains("secret-key"))
        assertFalse(saved.contains("103.8"))

        val dir = phone()
        val backup = BackupSteps(vault, dir).fetch()
        assertEquals("photo two.jpg", File(dir, "two.jpg").readText())
        val mine = AppState(ltaKey = "mine", widgetAlbum = mapOf(9 to "fav")).migrated()
        val after = backup.over(mine, backup.photos)
        assertEquals(state.watchlists, after.watchlists)
        assertEquals(state.albums, after.albums)
        assertEquals(state.places, after.places)
        assertEquals(state.pets, after.pets)
        assertEquals("mine", after.ltaKey)
        assertEquals(mapOf(9 to "fav"), after.widgetAlbum)
    }

    @Test fun anotherPhonesBackupIsNotOverwrittenUnlessAsked() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, phone("one.jpg", "two.jpg"))
        steps.save(state, "old", 5, replace = false)
        val before = vault.files.toMap()
        assertEquals("old", steps.save(AppState().migrated(), "new", 6, replace = false)?.install)
        assertEquals(before, vault.files.toMap())
        assertNull(steps.save(AppState().migrated(), "new", 6, replace = true))
        assertEquals("new", steps.latest()?.install)
    }

    @Test fun photosGoUpOnceAndLeaveWithTheAlbum() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, phone("one.jpg", "two.jpg"))
        steps.save(state, "a", 5, replace = false)
        val first = vault.files.entries.single { it.value.first.name == "one.jpg" }.key
        steps.save(state.copy(albums = listOf(Album("fav", "Favourites", listOf("one.jpg")))), "a", 6, replace = false)
        assertEquals(listOf("one.jpg", BackupSteps.MANIFEST), vault.names())
        assertTrue(first in vault.files)
        assertEquals(6L, steps.latest()?.madeAt)
    }

    @Test fun aBackupCutOffHalfwayKeepsTheOldOne() {
        val vault = Pretend()
        val steps = BackupSteps(vault, phone("one.jpg", "two.jpg"))
        runBlocking { steps.save(state, "a", 5, replace = false) }
        vault.failOn = BackupSteps.MANIFEST
        assertThrows(IOException::class.java) { runBlocking { steps.save(state.copy(albums = emptyList()), "a", 6, replace = false) } }
        assertEquals(5L, runBlocking { steps.latest() }?.madeAt)
        assertEquals(listOf("one.jpg", BackupSteps.MANIFEST, "two.jpg"), vault.names())
    }

    @Test fun aRestoreCutOffHalfwayLeavesNoBrokenPhoto() {
        val vault = Pretend()
        runBlocking { BackupSteps(vault, phone("one.jpg", "two.jpg")).save(state, "a", 5, replace = false) }
        vault.failOn = "two.jpg"
        val dir = phone()
        assertThrows(IOException::class.java) { runBlocking { BackupSteps(vault, dir).fetch() } }
        assertFalse(File(dir, "two.jpg").exists())
        assertFalse(File(dir, "two.jpg.part").exists())
    }

    @Test fun aPhotoThatNeverReachedDriveIsDropped() = runBlocking {
        val vault = Pretend()
        BackupSteps(vault, phone("one.jpg")).save(state, "a", 5, replace = false)
        val dir = phone()
        val backup = BackupSteps(vault, dir).fetch()
        val have = backup.photos.filter { File(dir, it).exists() }.toSet()
        assertEquals(listOf("one.jpg"), backup.over(AppState(), have).albums.single().photos)
    }

    @Test fun photoNamesCantReachOtherFiles() {
        val b = Backup(install = "a", madeAt = 1, albums = listOf(Album("x", "x", listOf("../datastore/purrlook.json", "a/b.jpg", "ok-1.jpg"))))
        assertEquals(setOf("ok-1.jpg"), b.photos)
    }

    @Test fun aNewerBackupAsksForAnUpdate() {
        val vault = Pretend()
        runBlocking { vault.put(BackupSteps.MANIFEST, "application/json", """{"version":99,"install":"a","madeAt":1}""".encodeToByteArray()) }
        val steps = BackupSteps(vault, phone())
        assertThrows(BackupProblem::class.java) { runBlocking { steps.fetch() } }
        assertThrows(BackupProblem::class.java) { runBlocking { steps.save(state, "a", 6, replace = false) } }
    }

    private fun zip(s: AppState, dir: File) = java.io.ByteArrayOutputStream().also { ZipBackup.write(s, "a", 5, dir, it) }.toByteArray()

    private fun zipOf(vararg entries: Pair<String, String>) = java.io.ByteArrayOutputStream().also { out ->
        java.util.zip.ZipOutputStream(out).use { z ->
            entries.forEach { (n, t) -> z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(t.encodeToByteArray()); z.closeEntry() }
        }
    }.toByteArray()

    @Test fun aZipBringsBackListsAndPhotos() {
        val bytes = zip(state, phone("one.jpg", "two.jpg"))
        val dir = phone()
        val b = ZipBackup.read(bytes.inputStream(), tmp.newFolder(), dir)
        assertEquals(state.watchlists, b.watchlists)
        assertEquals(state.albums, b.albums)
        assertEquals(setOf("one.jpg", "two.jpg"), dir.list()!!.toSet())
        assertEquals("photo one.jpg", File(dir, "one.jpg").readText())
    }

    @Test fun aZipLeavesOutThePhotoThatIsGoneAndTheKey() {
        val b = ZipBackup.read(zip(state, phone("one.jpg")).inputStream(), tmp.newFolder(), phone())
        assertEquals(listOf("one.jpg"), b.albums.single().photos)
        val text = java.util.zip.ZipInputStream(zip(state, phone()).inputStream()).let { it.nextEntry; it.readBytes().decodeToString() }
        assertFalse(text.contains("secret-key"))
    }

    @Test fun aBrokenOrForeignZipChangesNothing() {
        val whole = zip(state, phone("one.jpg", "two.jpg"))
        val bad = listOf(
            whole.copyOf(whole.size / 2),
            "not a zip".encodeToByteArray(),
            zipOf("readme.txt" to "hello"),
            zipOf(BackupSteps.MANIFEST to "{oops"),
            zipOf(BackupSteps.MANIFEST to """{"install":"a","madeAt":1,"albums":[{"id":"x","name":"x","photos":["one.jpg"]}]}"""),
        )
        for (b in bad) {
            val dir = phone()
            assertThrows(IOException::class.java) { ZipBackup.read(b.inputStream(), tmp.newFolder(), dir) }
            assertEquals(0, dir.list()!!.size)
        }
    }

    @Test fun aZipCantWriteOutsideThePhotos() {
        val root = tmp.newFolder()
        val work = File(root, "work").apply { mkdirs() }
        val dir = File(root, "photos").apply { mkdirs() }
        ZipBackup.read(zipOf("photos/../../evil.jpg" to "x", "../evil.jpg" to "x", BackupSteps.MANIFEST to """{"install":"a","madeAt":1}""").inputStream(), work, dir)
        assertEquals(setOf("work", "photos"), root.list()!!.toSet())
        assertEquals(0, work.list()!!.size + dir.list()!!.size)
    }

    /** Answers each request in turn with a canned reply and keeps what was sent. */
    private fun server(vararg replies: Pair<Int, String>, use: suspend (Drive, List<ByteArray>) -> Unit) {
        val got = java.util.Collections.synchronizedList(mutableListOf<ByteArray>())
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { socket ->
            thread(isDaemon = true) {
                for ((code, body) in replies) socket.accept().use { s ->
                    val input = s.getInputStream()
                    val head = java.io.ByteArrayOutputStream()
                    while (!head.toString("ISO-8859-1").endsWith("\r\n\r\n")) head.write(input.read())
                    val length = Regex("(?i)content-length: (\\d+)").find(head.toString("ISO-8859-1"))?.groupValues?.get(1)?.toInt() ?: 0
                    val sent = ByteArray(length)
                    java.io.DataInputStream(input).readFully(sent)
                    got += head.toByteArray() + sent
                    s.getOutputStream().write("HTTP/1.1 $code X\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
                }
            }
            runBlocking { use(Drive("tok", "http://127.0.0.1:${socket.localPort}"), got) }
        }
    }

    @Test fun driveListsEveryPageOfItsOwnFolder() = server(
        200 to """{"nextPageToken":"n+1","files":[{"id":"1","name":"a.jpg","createdTime":"t"}]}""",
        200 to """{"files":[{"id":"2","name":"b.jpg"}]}""",
    ) { drive, got ->
        assertEquals(listOf("1", "2"), drive.list().map { it.id })
        val first = got[0].decodeToString()
        assertTrue(first.contains("spaces=appDataFolder"))
        assertTrue(first.contains("Authorization: Bearer tok"))
        assertTrue(got[1].decodeToString().contains("pageToken=n%2B1"))
    }

    @Test fun driveUploadsIntoItsOwnFolder() = server(200 to "{}") { drive, got ->
        val photo = byteArrayOf(-1, -40, 0, 13, 10, 7)
        drive.put("a.jpg", "image/jpeg", photo)
        val all = got.single()
        val text = all.toString(Charsets.ISO_8859_1)
        assertTrue(text.startsWith("POST /upload/drive/v3/files?uploadType=multipart"))
        assertTrue(text.contains("""{"name":"a.jpg","parents":["appDataFolder"]}"""))
        val from = text.indexOf("Content-Type: image/jpeg\r\n\r\n") + "Content-Type: image/jpeg\r\n\r\n".length
        assertArrayEquals(photo, all.copyOfRange(from, from + photo.size))
    }

    @Test fun driveReportsARefusal() = server(403 to "{}") { drive, _ ->
        val e = runCatching { drive.delete("x") }.exceptionOrNull()
        assertEquals(403, (e as HttpException).code)
    }
}
