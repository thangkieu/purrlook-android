package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.Album
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backup
import com.thangkieu.purrlook.core.CoverChange
import com.thangkieu.purrlook.core.CoverRef
import com.thangkieu.purrlook.core.CoverSettings
import com.thangkieu.purrlook.core.CoverTap
import com.thangkieu.purrlook.core.Covers
import com.thangkieu.purrlook.core.Place
import com.thangkieu.purrlook.core.Watchlist
import com.thangkieu.purrlook.data.Account
import com.thangkieu.purrlook.data.BackupFiles
import com.thangkieu.purrlook.data.BackupJson
import com.thangkieu.purrlook.data.BackupProblem
import com.thangkieu.purrlook.data.BackupSteps
import com.thangkieu.purrlook.data.Choice
import com.thangkieu.purrlook.data.Drive
import com.thangkieu.purrlook.data.HttpException
import com.thangkieu.purrlook.data.Lock
import com.thangkieu.purrlook.data.SafetyCopies
import com.thangkieu.purrlook.data.Sealed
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

/** What [BackupTest.Pretend.names] calls a backup. */
private const val BACKUP = "backup"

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
        override suspend fun put(name: String, type: String, bytes: ByteArray, labels: Map<String, String>) {
            if (name == failOn) throw IOException("cut off")
            n++
            files["f$n"] = VaultFile("f$n", name, "2026-12-23T00:%02d:%02dZ".format(n / 60, n % 60), labels) to bytes
        }
        override suspend fun delete(id: String) {
            if (deletesLeft-- <= 0) throw IOException("cut off")
            files.remove(id)
        }
        /** The files' names, with the backups all as [BACKUP]. */
        fun names() = files.values.map { (f, _) -> if (f.labels["kind"] == "backup") BACKUP else f.name }.sorted()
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

    /** The phone's folders: photos in [dir], covers' stills and videos in folders beside it. */
    private fun at(dir: File) = BackupFiles(dir, File(dir.path + "-stills"), File(dir.path + "-videos"))
    private fun files(vararg photos: String) = at(phone(*photos))

    private val lock = Lock.of("mèo mun 9", ByteArray(16) { 1 }, 100_000)
    private fun remote(name: String, l: Lock = lock) = "${l.tag}.$name"
    private suspend fun BackupSteps.latest() = choices().firstOrNull()?.let { read(it) }
    private suspend fun BackupSteps.fetchLatest(l: Lock = lock) = fetch(latest()!!, l)
    private suspend fun BackupSteps.fetchLatest(choice: Choice, l: Lock = lock) = fetch(read(choice), l)

    @Test fun aNewPhoneGetsEverythingBackButTheKeyAndWidgets() = runBlocking {
        val vault = Pretend()
        assertEquals(1, BackupSteps(vault, files("one.jpg", "two.jpg"), "old").save(state, 5, lock))

        val dir = phone()
        val steps = BackupSteps(vault, at(dir), "new")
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
        BackupSteps(vault, files("one.jpg", "two.jpg"), "old").save(state, 5, lock)
        for ((f, bytes) in vault.files.values) {
            val t = bytes.toString(Charsets.ISO_8859_1)
            assertFalse(f.name, listOf("VOO", "Home", "Mimi", "photo one", "photo two").any { it in t })
        }
        val steps = BackupSteps(vault, at(dir), "new")
        val wrong = steps.latest()!!.lockFor("meo mun 9")
        assertTrue(runCatching { steps.fetchLatest(wrong) }.exceptionOrNull() is WrongPassword)
        assertEquals(0, dir.list()!!.size)
    }

    @Test fun aChangedBackupOrPhotoIsRefused() = runBlocking {
        val vault = Pretend()
        BackupSteps(vault, files("one.jpg", "two.jpg"), "old").save(state, 5, lock)
        val steps = BackupSteps(vault, files(), "a")
        assertTrue(runCatching { steps.latest()!!.copy(madeAt = 99).open(lock) }.exceptionOrNull() is WrongPassword)
        // Two photos swapped around in Drive.
        val (a, b) = listOf("one.jpg", "two.jpg").map { n -> vault.files.values.single { it.first.name == remote(n) } }
        vault.files[a.first.id] = a.first to b.second
        assertTrue(runCatching { steps.fetchLatest() }.exceptionOrNull() is BackupProblem)
    }

    @Test fun aNewPasswordLocksEverythingAgain() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, files("one.jpg", "two.jpg"), "a")
        steps.save(state, 5, lock)
        val newer = Lock.of("another one", ByteArray(16) { 2 }, 100_000)
        steps.save(state, 6, newer)
        assertEquals(listOf(remote("one.jpg", newer), remote("two.jpg", newer), BACKUP).sorted(), vault.names())
        assertFalse(steps.latest()!!.fits(lock))
        val dir = phone()
        BackupSteps(vault, at(dir), "new").fetchLatest(newer)
        assertEquals("photo one.jpg", File(dir, "one.jpg").readText())
    }

    @Test fun theSamePasswordTypedTwoWaysIsTheSame() {
        val salt = ByteArray(16)
        assertEquals(Lock.of("m\u00E8o", salt, 100_000).saved(), Lock.of("me\u0300o", salt, 100_000).saved())
        assertEquals(lock.saved(), Lock.restore(lock.saved())!!.saved())
        assertNull(Lock.restore("junk"))
        assertNull(Lock.restore(null))
    }

    /** Three phones on one account, one of them empty and one with a password of its own. */
    @Test fun eachPhoneKeepsItsOwnFive() = runBlocking {
        val vault = Pretend()
        val pixel = BackupSteps(vault, files("one.jpg", "two.jpg"), "p", "Pixel")
        val tablet = BackupSteps(vault, files("one.jpg", "two.jpg"), "t", "Tablet")
        val spare = BackupSteps(vault, files(), "s", "Mèo")
        val other = Lock.of("another one", ByteArray(16) { 2 }, 100_000)
        assertEquals(1, tablet.save(state, 1, lock))
        for (day in 2L..8L) assertEquals(minOf(day.toInt() - 1, 5), pixel.save(state.copy(albums = emptyList()), day, lock))
        spare.save(AppState().migrated(), 9, other)
        val seen = tablet.choices()
        assertEquals(listOf("Mèo") + List(5) { "Pixel" } + "Tablet", seen.map { it.device })
        assertEquals(listOf(9L, 8L, 7L, 6L, 5L, 4L, 1L), seen.map { it.madeAt })
        assertEquals(listOf(false, false, false, false, false, false, true), seen.map { it.here })
        // The Pixel shares the tablet's password and dropped its own photos, but not the tablet's.
        val dir = phone()
        val back = BackupSteps(vault, at(dir), "new").fetchLatest(seen.last())
        assertEquals(state.albums, back.albums)
        assertEquals("photo one.jpg", File(dir, "one.jpg").readText())
        // A new password on one phone leaves the others alone.
        assertEquals(1, tablet.save(state, 10, other))
        assertEquals(5, pixel.choices().count { it.here })
    }

    /** Restoring twice, onto a phone that goes on with the same password, never costs the first phone anything. */
    @Test fun aSecondPhoneGoesOnFromTheFirstOnesBackup() = runBlocking {
        val vault = Pretend()
        val first = BackupSteps(vault, files("one.jpg", "two.jpg"), "a", "First")
        first.save(state, 1, lock)
        val dir = phone()
        val second = BackupSteps(vault, at(dir), "b", "Second")
        repeat(2) {
            second.fetchLatest(second.choices().first { c -> !c.here })
            second.save(state, 2L + it, lock)
        }
        for (day in 4L..9L) second.save(state.copy(albums = emptyList()), day, lock)
        assertEquals(2, vault.files.size - 5 - 1)
        assertEquals("photo two.jpg", files().also { f -> BackupSteps(vault, f, "c").fetchLatest(first.choices().last()) }.at("two.jpg").readText())
    }

    /** What versions up to 1.3 saved: no labels, one name for every backup, the same locks. */
    @Test fun backupsFromTheOldFolderStillOpen() = runBlocking {
        val hidden = Pretend()
        val from = files("one.jpg", "two.jpg")
        for (n in listOf("one.jpg", "two.jpg")) hidden.put(remote(n), "x", lock.close(from.at(n).readBytes(), remote(n)))
        val sealed = Sealed.of(Backup.of(state, "before", 5), lock)
        hidden.put("purrlook-backup.locked", "application/json", BackupJson.json.encodeToString(Sealed.serializer(), sealed).encodeToByteArray())
        val dir = phone()
        val steps = BackupSteps(hidden, at(dir), "a", "Pixel", old = true)
        val choice = steps.choices().single()
        assertTrue(choice.old)
        assertFalse(choice.here)
        assertNull(choice.device)
        assertEquals(java.time.Instant.parse("2026-12-23T00:00:03Z").toEpochMilli(), choice.madeAt)
        val typed = steps.read(choice).lockFor("mèo mun 9")
        assertEquals(state.places, steps.fetchLatest(choice, typed).places)
        assertEquals("photo two.jpg", File(dir, "two.jpg").readText())
        // In the new folder, a file without Purr Widgets' labels isn't taken for a backup.
        assertEquals(emptyList<Choice>(), BackupSteps(hidden, at(dir), "a").choices())
    }

    @Test fun anEmptyAppIsTold() {
        fun empty(s: AppState) = Backup.of(s, "a", 0).isEmpty
        assertTrue(empty(AppState().migrated()))
        assertTrue(empty(AppState(ltaKey = "k", themeMode = com.thangkieu.purrlook.core.ThemeMode.Dark).migrated()))
        assertFalse(empty(state))
        val fresh = AppState().migrated()
        assertFalse(empty(fresh.copy(places = listOf(Place("p", "Home")))))
        assertFalse(empty(fresh.copy(lunarEvents = listOf(event))))
        assertFalse(empty(fresh.copy(covers = CoverSettings(listOf(CoverRef("1"))))))
        assertFalse(empty(fresh.copy(watchlists = listOf(Watchlist("a", "US", listOf("VOO"))))))
    }

    private val event = com.thangkieu.purrlook.core.LunarEvent("g", "Giỗ ông", day = 10, month = 3)

    @Test fun aBackupSaysWhatIsInIt() {
        val b = Backup.of(covered.copy(lunarEvents = listOf(event), favBuses = listOf("14", "196")), "a", 0)
        assertEquals("1 watchlist (1 stock), 1 place, 2 favourite buses, 2 photos, 3 covers, 1 lunar event, 1 pet", b.contents())
        assertEquals("only settings, no lists, places or photos", Backup(install = "a", madeAt = 0).contents())
    }

    @Test fun lunarEventsComeBack() = runBlocking {
        val vault = Pretend()
        BackupSteps(vault, files(), "a").save(state.copy(lunarEvents = listOf(event)), 5, lock)
        assertEquals(listOf(event), BackupSteps(vault, files(), "b").fetchLatest().over(AppState(), emptySet()).lunarEvents)
    }

    @Test fun backupsHaveReadableNamesAndShortLabels() {
        assertEquals("purr-widgets-backup-2026-12-26-2130.locked", BackupSteps.fileName(java.time.Instant.parse("2026-12-26T13:30:00Z").toEpochMilli(), java.time.ZoneId.of("Asia/Singapore")))
        assertEquals("Pixel", BackupSteps.labelFor("Pixel"))
        val cut = BackupSteps.labelFor("🐈".repeat(40))
        assertEquals("🐈".repeat(25), cut)
    }

    @Test fun goBackReachesPastTheLastRestore() {
        val copies = SafetyCopies(File(tmp.newFolder(), "x"))
        assertNull(copies.newest())
        fun day(n: Long) = Backup(install = "a", madeAt = n, places = listOf(Place("p", "Day $n")), albums = listOf(Album("f", "F", listOf("p$n.jpg"))))
        for (n in 1L..7L) copies.add(day(n))
        assertEquals(listOf(7L, 6L, 5L, 4L, 3L), copies.all().map { it.second.madeAt })
        assertEquals((3..7).map { "p$it.jpg" }.toSet(), copies.held())
        copies.newest()!!.first.delete()
        assertEquals("Day 6", copies.newest()!!.second.places.single().name)
        // Even with the phone's clock turned back, the newest copy is the last one made.
        copies.add(day(2))
        assertEquals(2L, copies.newest()!!.second.madeAt)
    }

    @Test fun photosGoUpOnceAndLeaveWithTheAlbum() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, files("one.jpg", "two.jpg"), "a")
        steps.save(state, 5, lock)
        val first = vault.files.entries.single { it.value.first.name == remote("one.jpg") }.key
        steps.save(state.copy(albums = listOf(Album("fav", "Favourites", listOf("one.jpg")))), 6, lock)
        // The older backup still uses the second photo.
        assertEquals(listOf(remote("one.jpg"), remote("two.jpg"), BACKUP, BACKUP).sorted(), vault.names())
        assertTrue(first in vault.files)
        assertEquals(6L, steps.latest()?.madeAt)
        for (day in 7L..10L) steps.save(state.copy(albums = listOf(Album("fav", "Favourites", listOf("one.jpg")))), day, lock)
        assertEquals((listOf(remote("one.jpg")) + List(5) { BACKUP }).sorted(), vault.names())
        assertTrue(first in vault.files)
    }

    @Test fun theLatestFiveCanBeRestored() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, files("one.jpg", "two.jpg"), "a")
        for (day in 1L..7L) steps.save(state.copy(places = listOf(Place("p", "Day $day"))), day, lock)
        val dir = phone()
        val there = BackupSteps(vault, at(dir), "new")
        val choices = there.choices()
        assertEquals(listOf(7L, 6L, 5L, 4L, 3L), choices.map { it.madeAt })
        assertEquals("Day 3", there.fetchLatest(choices.last()).places.single().name)
        assertEquals("photo two.jpg", File(dir, "two.jpg").readText())
    }

    @Test fun aDamagedBackupLeavesTheOthersToChooseFrom() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, files("one.jpg", "two.jpg"), "a")
        assertEquals(0, steps.choices().size)
        steps.save(state, 5, lock)
        vault.put("x", "application/json", "{oops".encodeToByteArray(), mapOf("kind" to "backup"))
        val (bad, good) = steps.choices()
        assertTrue(runCatching { steps.read(bad) }.exceptionOrNull() is BackupProblem)
        assertEquals(5L, steps.read(good).madeAt)
    }

    @Test fun tidyingUpWithoutAConnectionDeletesNothing() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, files("one.jpg", "two.jpg"), "a")
        steps.save(state, 5, lock)
        vault.getFails = true
        assertEquals(2, steps.save(state.copy(albums = emptyList()), 6, lock))
        vault.getFails = false
        assertEquals(listOf(remote("one.jpg"), remote("two.jpg"), BACKUP, BACKUP).sorted(), vault.names())
    }

    @Test fun deletingAllLeavesNothing() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, files("one.jpg", "two.jpg"), "a")
        steps.save(state, 5, lock)
        steps.save(state, 6, lock)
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
        val steps = BackupSteps(vault, files("one.jpg", "two.jpg"), "a")
        runBlocking { steps.save(state, 5, lock) }
        val names = vault.names()
        val newer = Lock.of("another one", ByteArray(16) { 2 }, 100_000)
        vault.failOn = remote("two.jpg", newer)
        assertThrows(IOException::class.java) { runBlocking { steps.save(state, 6, newer) } }
        vault.failOn = null
        assertTrue(vault.names().containsAll(names))
        assertEquals(state.watchlists, runBlocking { steps.fetchLatest() }.watchlists)
    }

    @Test fun aRestoreCutOffHalfwayLeavesNoBrokenPhoto() {
        val vault = Pretend()
        runBlocking { BackupSteps(vault, files("one.jpg", "two.jpg"), "a").save(state, 5, lock) }
        vault.failOn = remote("two.jpg")
        val dir = phone()
        assertThrows(IOException::class.java) { runBlocking { BackupSteps(vault, at(dir), "new").fetchLatest() } }
        assertFalse(File(dir, "two.jpg").exists())
        assertFalse(File(dir, "two.jpg.part").exists())
    }

    @Test fun aPhotoThatNeverReachedDriveIsDropped() = runBlocking {
        val vault = Pretend()
        BackupSteps(vault, files("one.jpg"), "a").save(state, 5, lock)
        val dir = phone()
        val backup = BackupSteps(vault, at(dir), "new").fetchLatest()
        val have = backup.photos.filter { File(dir, it).exists() }.toSet()
        assertEquals(listOf("one.jpg"), backup.over(AppState(), have).albums.single().photos)
    }

    @Test fun photoNamesCantReachOtherFiles() {
        val b = Backup(install = "a", madeAt = 1, albums = listOf(Album("x", "x", listOf("../datastore/purrlook.json", "a/b.jpg", "ok-1.jpg"))))
        assertEquals(setOf("ok-1.jpg"), b.photos)
    }

    private val covered = state.copy(
        covers = CoverSettings(
            listOf(CoverRef("11", zoom = 2f, x = 0.2f, y = 0.8f), CoverRef("12"), CoverRef("13")),
            shownId = "12", change = CoverChange.Hour, changedAt = 7, tap = CoverTap.Covers, dim = 0.3f, blur = 1f, match = false,
        ),
    )

    /** A phone with a photo cover 11 and a video cover 12. The picture of 13 has gone missing. */
    private fun withCovers() = files("one.jpg", "two.jpg").also { f ->
        for (n in listOf("covers/11.jpg", "covers/12.jpg", "covers/12.mp4")) f.add(n) { it.writeText("file $n") }
    }

    private fun checkCovers(b: Backup, f: BackupFiles) {
        assertEquals("file covers/11.jpg", f.at("covers/11.jpg").readText())
        assertEquals("file covers/12.mp4", f.at("covers/12.mp4").readText())
        assertFalse(f.has("covers/11.mp4"))
        val after = b.over(AppState(covers = CoverSettings(listOf(CoverRef("99")))), f.present(b)).covers
        assertEquals(covered.covers.copy(list = covered.covers.list.take(2)), after)
    }

    @Test fun driveBringsBackCoversWithTheirPlacesAndSettings() = runBlocking {
        val vault = Pretend()
        BackupSteps(vault, withCovers(), "a").save(covered, 5, lock)
        for ((f, bytes) in vault.files.values) assertFalse(f.name, "file covers" in bytes.toString(Charsets.ISO_8859_1))
        val new = files()
        checkCovers(BackupSteps(vault, new, "new").fetchLatest(), new)
    }

    @Test fun aZipBringsBackCoversWithTheirPlacesAndSettings() {
        val out = java.io.ByteArrayOutputStream().also { ZipBackup.write(covered, "a", 5, withCovers(), it) }
        val new = files()
        checkCovers(unzip(out.toByteArray().inputStream(), new), new)
    }

    @Test fun aZipWithoutACoversVideoIsIncomplete() {
        val manifest = """{"install":"a","madeAt":1,"covers":{"list":[{"id":"12"}]},"coverVideos":["12"]}"""
        val new = files()
        assertThrows(BackupProblem::class.java) {
            unzip(zipOf(BackupSteps.MANIFEST to manifest, "covers/12.jpg" to "x").inputStream(), new)
        }
        assertFalse(new.has("covers/12.jpg"))
    }

    @Test fun coversGoUpOnceAndLeaveWithTheLastBackupThatHasThem() = runBlocking {
        val vault = Pretend()
        val steps = BackupSteps(vault, withCovers(), "a")
        steps.save(covered, 5, lock)
        val video = vault.files.values.single { it.first.name == remote("covers/12.mp4") }.first.id
        val less = covered.copy(covers = covered.covers.without("12"))
        for (day in 6L..9L) steps.save(less, day, lock)
        assertTrue(video in vault.files)
        steps.save(less, 10, lock)
        assertFalse(video in vault.files)
        assertTrue(remote("covers/11.jpg") in vault.names())
    }

    /** A slow connection may need several tries for the videos; what got there isn't sent again. */
    @Test fun aSaveCutOffHalfwayCarriesOn() {
        val vault = Pretend()
        val steps = BackupSteps(vault, withCovers(), "a")
        vault.failOn = remote("covers/12.mp4")
        assertThrows(IOException::class.java) { runBlocking { steps.save(covered, 5, lock) } }
        val sent = vault.files.keys.toSet()
        assertTrue(sent.isNotEmpty())
        vault.failOn = null
        runBlocking { steps.save(covered, 6, lock) }
        assertTrue(vault.files.keys.containsAll(sent))
        assertEquals(1, vault.names().count { it == remote("covers/11.jpg") })
    }

    /** Backups from before covers were in them leave the phone's covers alone; ones that say there are none don't. */
    @Test fun anOlderBackupKeepsThisPhonesCovers() {
        val old = BackupJson.read("""{"version":1,"install":"old","madeAt":5}""")
        assertEquals(covered.covers, old.over(covered, emptySet()).covers)
        assertEquals(emptyList<CoverRef>(), Backup.of(AppState(), "a", 1).over(covered, emptySet()).covers.list)
    }

    @Test fun coverIdsCantReachOtherFiles() {
        val bad = CoverSettings(listOf(CoverRef("../../databases/x"), CoverRef("ok"), CoverRef("a/b")))
        val b = Backup(install = "a", madeAt = 1, covers = bad, coverVideos = listOf("../y", "ok", "other"))
        assertEquals(setOf("covers/ok.jpg", "covers/ok.mp4"), b.coverFiles)
        assertEquals(listOf("ok"), b.over(AppState(), b.files).covers.list.map { it.id })
        val new = files()
        val root = new.at("x.jpg").parentFile!!.parentFile!!
        val before = root.walk().toSet()
        ZipBackup.read(zipOf("covers/../../evil.jpg" to "x", "covers/a/b.mp4" to "x", "covers/x.sh" to "x", BackupSteps.MANIFEST to """{"install":"a","madeAt":1}""").inputStream(), File(root, "w").apply { mkdirs() }).also { b -> ZipBackup.place(b, File(root, "w"), new) }
        assertEquals(before + File(root, "w"), root.walk().toSet())
    }

    /** Covers that take turns must not make a new backup every day. */
    @Test fun onlyChangesYouMadeAreWorthABackup() {
        fun of(c: CoverSettings) = Backup.of(AppState(covers = c), "a", 0).settled()
        val c = covered.covers
        assertEquals(of(c), of(c.next(99)))
        assertFalse(of(c) == of(c.showing(Covers.PAINTED, 7)))
        assertFalse(of(c) == of(c.moved("11", 2)))
        assertFalse(of(c) == of(c.placing(CoverRef("11"))))
        assertFalse(of(c) == of(c.copy(dim = 0f)))
    }

    @Test fun aNewerBackupAsksForAnUpdate() {
        val vault = Pretend()
        val newer = """{"format":99,"install":"a","madeAt":1,"salt":"","rounds":1,"data":""}"""
        runBlocking { vault.put("x", "application/json", newer.encodeToByteArray(), mapOf("kind" to "backup", "install" to "b")) }
        val steps = BackupSteps(vault, files(), "a")
        assertThrows(BackupProblem::class.java) { runBlocking { steps.latest() } }
        assertThrows(BackupProblem::class.java) { BackupJson.read("""{"version":99,"install":"a","madeAt":1}""") }
    }

    private fun zip(s: AppState, dir: File) = java.io.ByteArrayOutputStream().also { ZipBackup.write(s, "a", 5, at(dir), it) }.toByteArray()

    private fun unzip(from: java.io.InputStream, phone: BackupFiles): Backup {
        val work = tmp.newFolder()
        return ZipBackup.read(from, work).also { ZipBackup.place(it, work, phone) }
    }

    private fun zipOf(vararg entries: Pair<String, String>) = java.io.ByteArrayOutputStream().also { out ->
        java.util.zip.ZipOutputStream(out).use { z ->
            entries.forEach { (n, t) -> z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(t.encodeToByteArray()); z.closeEntry() }
        }
    }.toByteArray()

    @Test fun aZipBringsBackListsAndPhotos() {
        val bytes = zip(state, phone("one.jpg", "two.jpg"))
        val dir = phone()
        val b = unzip(bytes.inputStream(), at(dir))
        assertEquals(state.watchlists, b.watchlists)
        assertEquals(state.albums, b.albums)
        assertEquals(setOf("one.jpg", "two.jpg"), dir.list()!!.toSet())
        assertEquals("photo one.jpg", File(dir, "one.jpg").readText())
    }

    @Test fun aZipLeavesOutThePhotoThatIsGoneAndTheKey() {
        val b = unzip(zip(state, phone("one.jpg")).inputStream(), at(phone()))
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
            assertThrows(IOException::class.java) { unzip(b.inputStream(), at(dir)) }
            assertEquals(0, dir.list()!!.size)
        }
    }

    @Test fun aZipCantWriteOutsideThePhotos() {
        val root = tmp.newFolder()
        val work = File(root, "work").apply { mkdirs() }
        val dir = File(root, "photos").apply { mkdirs() }
        ZipBackup.read(zipOf("photos/../../evil.jpg" to "x", "../evil.jpg" to "x", BackupSteps.MANIFEST to """{"install":"a","madeAt":1}""").inputStream(), work).also { b -> ZipBackup.place(b, work, at(dir)) }
        assertEquals(setOf("work", "photos"), root.list()!!.toSet())
        assertEquals(0, work.list()!!.size + dir.list()!!.size)
    }

    /** Answers each request in turn with a canned reply and keeps what was sent. */
    private fun server(vararg replies: Pair<Int, String>, place: String? = null, hidden: Boolean = false, use: suspend (Drive, List<ByteArray>) -> Unit) {
        val got = java.util.Collections.synchronizedList(mutableListOf<ByteArray>())
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { socket ->
            thread(isDaemon = true) {
                for ((code, body) in replies) socket.accept().use { s ->
                    val input = s.getInputStream()
                    val head = java.io.ByteArrayOutputStream()
                    while (!head.toString("ISO-8859-1").endsWith("\r\n\r\n")) head.write(input.read())
                    val length = Regex("(?im)^content-length: (\\d+)").find(head.toString("ISO-8859-1"))?.groupValues?.get(1)?.toInt() ?: 0
                    val sent = ByteArray(length)
                    java.io.DataInputStream(input).readFully(sent)
                    got += head.toByteArray() + sent
                    s.getOutputStream().write("HTTP/1.1 $code X\r\nContent-Length: ${body.length}\r\n${place?.let { "Location: http://127.0.0.1:${socket.localPort}$it\r\n" }.orEmpty()}Connection: close\r\n\r\n$body".toByteArray())
                }
            }
            runBlocking { use(Drive("tok", hidden, "http://127.0.0.1:${socket.localPort}"), got) }
        }
    }

    @Test fun driveListsEveryPageOfItsOwnFolder() = server(
        200 to """{"nextPageToken":"n+1","files":[{"id":"1","name":"a.jpg","createdTime":"t"}]}""",
        200 to """{"files":[{"id":"2","name":"b.jpg"}]}""",
    ) { drive, got ->
        assertEquals(listOf("1", "2"), drive.list().map { it.id })
        val first = java.net.URLDecoder.decode(got[0].decodeToString(), "UTF-8")
        assertTrue(first.contains("spaces=drive&q=trashed = false and appProperties has { key='app' and value='purr-widgets' }"))
        assertTrue(first.contains("Authorization: Bearer tok"))
        assertTrue(got[1].decodeToString().contains("pageToken=n%2B1"))
    }

    @Test fun driveReadsTheLabels() = server(200 to """{"files":[{"id":"1","name":"a","appProperties":{"app":"purr-widgets","device":"Pixel"}}]}""") { drive, _ ->
        assertEquals("Pixel", drive.list().single().labels["device"])
    }

    @Test fun driveReadsTheOldHiddenFolder() = server(200 to """{"files":[{"id":"1","name":"a"}]}""", hidden = true) { drive, got ->
        assertEquals("1", drive.list().single().id)
        assertTrue(got[0].decodeToString().contains("spaces=appDataFolder&"))
        assertTrue(runCatching { drive.put("a", "b", ByteArray(1)) }.isFailure)
    }

    /** The folder is made once, and used again for the next file. */
    @Test fun driveUploadsIntoItsOwnFolder() = server(200 to """{"files":[]}""", 200 to """{"id":"dir"}""", 200 to "{}", 200 to "{}") { drive, got ->
        val photo = byteArrayOf(-1, -40, 0, 13, 10, 7)
        drive.put("a.jpg", "image/jpeg", photo, mapOf("install" to "p"))
        drive.put("b.jpg", "image/jpeg", photo)
        assertTrue(got[1].decodeToString().endsWith("""{"name":"Purr Widgets backups","mimeType":"application/vnd.google-apps.folder","appProperties":{"app":"purr-widgets"}}"""))
        val all = got[2]
        val text = all.toString(Charsets.ISO_8859_1)
        assertTrue(text.startsWith("POST /upload/drive/v3/files?uploadType=multipart"))
        assertTrue(text.contains("""{"name":"a.jpg","parents":["dir"],"appProperties":{"app":"purr-widgets","install":"p"}}"""))
        val from = text.indexOf("Content-Type: image/jpeg\r\n\r\n") + "Content-Type: image/jpeg\r\n\r\n".length
        assertArrayEquals(photo, all.copyOfRange(from, from + photo.size))
        assertTrue(got[3].toString(Charsets.ISO_8859_1).startsWith("POST /upload"))
    }

    /** Google's quick way takes 5 MB at most, and a cover video can be 15 MB. */
    @Test fun driveUploadsBigFilesInTwoSteps() {
        val video = ByteArray(6 * 1024 * 1024) { (it % 251).toByte() }
        server(200 to """{"files":[{"id":"dir"}]}""", 200 to "", 200 to "{}", place = "/upload/here?upload_id=9") { drive, got ->
            drive.put("v.mp4", "application/octet-stream", video)
            val ask = got[1].decodeToString()
            assertTrue(ask.startsWith("POST /upload/drive/v3/files?uploadType=resumable"))
            assertTrue(ask.contains("X-Upload-Content-Length: ${video.size}"))
            assertTrue(ask.endsWith("""{"name":"v.mp4","parents":["dir"],"appProperties":{"app":"purr-widgets"}}"""))
            assertTrue(got[2].copyOf(60).decodeToString().startsWith("PUT /upload/here?upload_id=9"))
            assertArrayEquals(video, got[2].copyOfRange(got[2].size - video.size, got[2].size))
        }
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

    @Test fun driveReportsARefusal() = server(403 to "{}", 403 to """{"error":{"code":403,"errors":[{"reason":"storageQuotaExceeded"}]}}""") { drive, _ ->
        val e = runCatching { drive.delete("x") }.exceptionOrNull()
        assertEquals(403, (e as HttpException).code)
        assertEquals("storageQuotaExceeded", (runCatching { drive.list() }.exceptionOrNull() as HttpException).reason)
    }
}
