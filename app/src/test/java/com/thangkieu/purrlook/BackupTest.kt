package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.Album
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backup
import com.thangkieu.purrlook.core.Place
import com.thangkieu.purrlook.core.Watchlist
import com.thangkieu.purrlook.data.Account
import com.thangkieu.purrlook.data.BackupJson
import com.thangkieu.purrlook.data.BackupProblem
import com.thangkieu.purrlook.data.BackupSteps
import com.thangkieu.purrlook.data.Drive
import com.thangkieu.purrlook.data.HttpException
import com.thangkieu.purrlook.data.Lock
import com.thangkieu.purrlook.data.Vault
import com.thangkieu.purrlook.data.VaultFile
import com.thangkieu.purrlook.data.WrongPassword
import com.thangkieu.purrlook.data.ZipBackup
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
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
        var getFails = false
        var deletesLeft = Int.MAX_VALUE
        private var n = 0
        override suspend fun list() = files.values.map { it.first }
        override suspend fun get(id: String): ByteArray {
            if (getFails || files.getValue(id).first.name == failOn) throw IOException("cut off")
            return files.getValue(id).second
        }
        override suspend fun put(name: String, type: String, bytes: ByteArray) {
            if (name == failOn) throw IOException("cut off")
            n++
            files["f$n"] = VaultFile("f$n", name, "2026-12-23T00:00:%02dZ".format(n)) to bytes
        }
        override suspend fun delete(id: String) {
            if (deletesLeft-- <= 0) throw IOException("cut off")
            files.remove(id)
        }
        fun names() = files.values.map { it.first.name }.sorted()
    }

    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject

    private val state = AppState(
        watchlists = listOf(Watchlist("a", "US", listOf("VOO"))),
        ltaKey = "secret-key",
        nearLat = 1.3, nearLon = 103.8,
        places = listOf(Place("p", "Home")),
        albums = listOf(Album("fav", "Favourites", listOf("one.jpg", "two.jpg"))),
        pets = json("""{"Cat":{"species":"Cat","name":"Mimi","careDays":9,"savedAt":5,"goodDays":["2026-12-24"]}}"""),
        gifts = json("""{"Bell":2,"Christmas":1}"""),
        treatYear = json("""{"Christmas":2026}"""),
        widgetAlbum = mapOf(4 to "fav"),
    )

    private fun phone(vararg photos: String): File = tmp.newFolder().also { d -> photos.forEach { File(d, it).writeText("photo $it") } }

    private val lock = Lock.of("mèo mun 9", ByteArray(16) { 1 }, 100_000)
    private fun remote(name: String, l: Lock = lock) = "${l.tag}.$name"
    private suspend fun BackupSteps.fetchLatest(l: Lock = lock) = fetch(latest()!!, l)

    @Test fun aNewPhoneGetsEverythingBackButTheKeyAndWidgets() = runBlocking {
        val vault = Pretend()
        assertNull(BackupSteps(vault, phone("one.jpg", "two.jpg")).save(state, "old", 5, lock, replace = false))

        val dir = phone()
        val steps = BackupSteps(vault, dir)
        // A new phone has only the password.
        val backup = steps.fetchLatest(steps.latest()!!.lockFor("mèo mun 9"))
        assertEquals("photo two.jpg", File(dir, "two.jpg").readText())
        val text = String(BackupJson.write(backup))
        assertFalse(text.contains("secret-key"))
        assertFalse(text.contains("103.8"))
        val mine = AppState(ltaKey = "mine", widgetAlbum = mapOf(9 to "fav")).migrated()
        val after = backup.over(mine, backup.photos)
        assertEquals(state.watchlists, after.watchlists)
        assertEquals(state.albums, after.albums)
        assertEquals(state.places, after.places)
        assertEquals(state.pets, after.pets)
        assertEquals(state.gifts, after.gifts)
        assertEquals(state.treatYear, after.treatYear)
        assertEquals("mine", after.ltaKey)
        assertEquals(mapOf(9 to "fav"), after.widgetAlbum)
    }

    /** Phones and backups from before the pet widget moved to Purr Pet still open, and what they hold can still go there. */
    @Test fun thePetsOfOlderVersionsArePassedOnUntouched() {
        val pets = """{"Cat":{"species":"Cat","name":"Mimi","careDays":9,"lastMove":"Stroke","lastGift":"Bell","hiding":null},"Marimo":{"species":"Marimo","name":"Bo"}}"""
        val rest = """"pets":$pets,"gifts":{"Bell":2,"Christmas":1},"treatYear":{"Christmas":2026}"""
        val saved = BackupJson.json.decodeFromString(
            AppState.serializer(),
            """{$rest,"widgetPet":{"7":"Cat"},"widgetStyle":{"7":{"frosted":true,"festive":false}}}""",
        ).migrated()
        val old = BackupJson.read("""{"version":1,"install":"old","madeAt":5,$rest}""")
        for (state in listOf(saved, old.over(AppState(), emptySet()))) {
            val out = json(String(BackupJson.write(Backup.of(state, "new", 6))))
            assertEquals(json(pets), out["pets"])
            assertEquals(json("""{"Bell":2,"Christmas":1}"""), out["gifts"])
            assertEquals(json("""{"Christmas":2026}"""), out["treatYear"])
        }
    }

    @Test fun nothingInDriveCanBeReadWithoutThePassword() = runBlocking {
        val vault = Pretend()
        val dir = phone()
        BackupSteps(vault, phone("one.jpg", "two.jpg")).save(state, "old", 5, lock, replace = false)
        for ((f, bytes) in vault.files.values) {
            val t = bytes.toString(Charsets.ISO_8859_1)
            assertFalse(f.name, listOf("VOO", "Home", "Mimi", "photo one", "photo two").any { it in t })
        }
        val steps = BackupSteps(vault, dir)
        val wrong = steps.latest()!!.lockFor("meo mun 9")
        assertTrue(runCatching { steps.fetchLatest(wrong) }.exceptionOrNull() is WrongPassword)
        assertEquals(0, dir.list()!!.size)
    }

    @Test fun aChangedBackupOrPhotoIsRefused() = runBlocking {
        val vault = Pretend()
        BackupSteps(vault, phone("one.jpg", "two.jpg")).save(state, "old", 5, lock, replace = false)
        val steps = BackupSteps(vault, phone())
        assertTrue(runCatching { steps.latest()!!.copy(madeAt = 99).open(lock) }.exceptionOrNull() is WrongPassword)
        // Two photos swapped around in Drive.
        val (a, b) = listOf("one.jpg", "two.jpg").map { n -> vault.files.values.single { it.first.name == remote(n) } }
        vault.files[a.first.id] = a.first to b.second
        assertTrue(runCatching { steps.fetchLatest() }.exceptionOrNull() is BackupProblem)
    }

    @Test fun aNewPasswordLocksEverythingAgain() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, phone("one.jpg", "two.jpg"))
        steps.save(state, "a", 5, lock, replace = false)
        val newer = Lock.of("another one", ByteArray(16) { 2 }, 100_000)
        steps.save(state, "a", 6, newer, replace = false)
        assertEquals(listOf(remote("one.jpg", newer), remote("two.jpg", newer), BackupSteps.SEALED).sorted(), vault.names())
        assertFalse(steps.latest()!!.fits(lock))
        val dir = phone()
        BackupSteps(vault, dir).fetchLatest(newer)
        assertEquals("photo one.jpg", File(dir, "one.jpg").readText())
    }

    @Test fun theSamePasswordTypedTwoWaysIsTheSame() {
        val salt = ByteArray(16)
        assertEquals(Lock.of("m\u00E8o", salt, 100_000).saved(), Lock.of("me\u0300o", salt, 100_000).saved())
        assertEquals(lock.saved(), Lock.restore(lock.saved())!!.saved())
        assertNull(Lock.restore("junk"))
        assertNull(Lock.restore(null))
    }

    @Test fun anotherPhonesBackupIsNotOverwrittenUnlessAsked() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, phone("one.jpg", "two.jpg"))
        steps.save(state, "old", 5, lock, replace = false)
        val before = vault.files.toMap()
        assertEquals("old", steps.save(AppState().migrated(), "new", 6, lock, replace = false)?.install)
        assertEquals(before, vault.files.toMap())
        assertNull(steps.save(AppState().migrated(), "new", 6, lock, replace = true))
        assertEquals("new", steps.latest()?.install)
    }

    @Test fun photosGoUpOnceAndLeaveWithTheAlbum() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, phone("one.jpg", "two.jpg"))
        steps.save(state, "a", 5, lock, replace = false)
        val first = vault.files.entries.single { it.value.first.name == remote("one.jpg") }.key
        steps.save(state.copy(albums = listOf(Album("fav", "Favourites", listOf("one.jpg")))), "a", 6, lock, replace = false)
        // The older backup still uses the second photo.
        assertEquals(listOf(remote("one.jpg"), remote("two.jpg"), BackupSteps.SEALED, BackupSteps.SEALED).sorted(), vault.names())
        assertTrue(first in vault.files)
        assertEquals(6L, steps.latest()?.madeAt)
        for (day in 7L..8L) steps.save(state.copy(albums = listOf(Album("fav", "Favourites", listOf("one.jpg")))), "a", day, lock, replace = false)
        assertEquals((listOf(remote("one.jpg")) + List(3) { BackupSteps.SEALED }).sorted(), vault.names())
        assertTrue(first in vault.files)
    }

    @Test fun theLatestThreeCanBeRestored() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, phone("one.jpg", "two.jpg"))
        for (day in 1L..5L) steps.save(state.copy(places = listOf(Place("p", "Day $day"))), "a", day, lock, replace = false)
        val dir = phone()
        val there = BackupSteps(vault, dir)
        val choices = there.choices()
        assertEquals(listOf(5L, 4L, 3L), choices.map { it.madeAt })
        assertEquals("Day 3", there.fetch(choices.last(), lock).places.single().name)
        assertEquals("photo two.jpg", File(dir, "two.jpg").readText())
    }

    @Test fun aDamagedBackupLeavesTheOthersToChooseFrom() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, phone("one.jpg", "two.jpg"))
        assertEquals(0, steps.choices().size)
        steps.save(state, "a", 5, lock, replace = false)
        vault.put(BackupSteps.SEALED, "application/json", "{oops".encodeToByteArray())
        assertEquals(listOf(5L), steps.choices().map { it.madeAt })
        vault.files.remove(vault.files.values.first { it.first.name == BackupSteps.SEALED }.first.id)
        assertTrue(runCatching { steps.choices() }.exceptionOrNull() is BackupProblem)
    }

    @Test fun tidyingUpWithoutAConnectionDeletesNothing() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, phone("one.jpg", "two.jpg"))
        steps.save(state, "a", 5, lock, replace = false)
        vault.getFails = true
        assertNull(steps.save(state.copy(albums = emptyList()), "a", 6, lock, replace = true))
        vault.getFails = false
        assertEquals(listOf(remote("one.jpg"), remote("two.jpg"), BackupSteps.SEALED, BackupSteps.SEALED).sorted(), vault.names())
    }

    @Test fun deletingAllLeavesNothing() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, phone("one.jpg", "two.jpg"))
        steps.save(state, "a", 5, lock, replace = false)
        steps.save(state, "a", 6, lock, replace = false)
        // Cut off halfway: the backups are gone first, so none is left without its photos.
        vault.deletesLeft = 3
        assertTrue(runCatching { steps.clear() }.exceptionOrNull() is IOException)
        assertNull(steps.latest())
        vault.deletesLeft = Int.MAX_VALUE
        steps.clear()
        assertEquals(0, vault.files.size)
    }

    @Test fun aBackupCutOffHalfwayKeepsTheOldOne() {
        val vault = Pretend()
        val steps = BackupSteps(vault, phone("one.jpg", "two.jpg"))
        runBlocking { steps.save(state, "a", 5, lock, replace = false) }
        val names = vault.names()
        val newer = Lock.of("another one", ByteArray(16) { 2 }, 100_000)
        vault.failOn = remote("two.jpg", newer)
        assertThrows(IOException::class.java) { runBlocking { steps.save(state, "a", 6, newer, replace = false) } }
        vault.failOn = null
        assertTrue(vault.names().containsAll(names))
        assertEquals(state.watchlists, runBlocking { steps.fetchLatest() }.watchlists)
    }

    @Test fun aRestoreCutOffHalfwayLeavesNoBrokenPhoto() {
        val vault = Pretend()
        runBlocking { BackupSteps(vault, phone("one.jpg", "two.jpg")).save(state, "a", 5, lock, replace = false) }
        vault.failOn = remote("two.jpg")
        val dir = phone()
        assertThrows(IOException::class.java) { runBlocking { BackupSteps(vault, dir).fetchLatest() } }
        assertFalse(File(dir, "two.jpg").exists())
        assertFalse(File(dir, "two.jpg.part").exists())
    }

    @Test fun aPhotoThatNeverReachedDriveIsDropped() = runBlocking {
        val vault = Pretend()
        BackupSteps(vault, phone("one.jpg")).save(state, "a", 5, lock, replace = false)
        val dir = phone()
        val backup = BackupSteps(vault, dir).fetchLatest()
        val have = backup.photos.filter { File(dir, it).exists() }.toSet()
        assertEquals(listOf("one.jpg"), backup.over(AppState(), have).albums.single().photos)
    }

    @Test fun photoNamesCantReachOtherFiles() {
        val b = Backup(install = "a", madeAt = 1, albums = listOf(Album("x", "x", listOf("../datastore/purrlook.json", "a/b.jpg", "ok-1.jpg"))))
        assertEquals(setOf("ok-1.jpg"), b.photos)
    }

    @Test fun aNewerBackupAsksForAnUpdate() {
        val vault = Pretend()
        val newer = """{"format":99,"install":"a","madeAt":1,"salt":"","rounds":1,"data":""}"""
        runBlocking { vault.put(BackupSteps.SEALED, "application/json", newer.encodeToByteArray()) }
        val steps = BackupSteps(vault, phone())
        assertThrows(BackupProblem::class.java) { runBlocking { steps.latest() } }
        assertThrows(BackupProblem::class.java) { runBlocking { steps.save(state, "a", 6, lock, replace = false) } }
        assertThrows(BackupProblem::class.java) { BackupJson.read("""{"version":99,"install":"a","madeAt":1}""") }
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

    @Test fun driveSaysWhoseItIs() = server(
        200 to """{"user":{"displayName":"Mimi","emailAddress":"mimi@example.com"}}""",
        200 to "{}",
    ) { drive, got ->
        assertEquals(Account("Mimi", "mimi@example.com"), drive.account())
        assertTrue(got[0].decodeToString().startsWith("GET /drive/v3/about?fields=user(displayName,emailAddress)"))
        assertEquals(Account("", ""), drive.account())
    }

    @Test fun deletingWhatIsAlreadyGoneIsFine() = server(404 to "{}") { drive, _ -> drive.delete("x") }

    @Test fun driveReportsARefusal() = server(403 to "{}") { drive, _ ->
        val e = runCatching { drive.delete("x") }.exceptionOrNull()
        assertEquals(403, (e as HttpException).code)
    }
}
