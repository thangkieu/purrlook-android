package com.thangkieu.purrlook

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.purrlook.core.CoverRef
import com.thangkieu.purrlook.data.CoverFiles
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.ui.CoverVideo
import com.thangkieu.purrlook.ui.VideoTexture
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** Uses the emulator's real video encoder and player: a picked video becomes a light copy, and plays only while you can see it. */
class CoverVideoTest {
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val ctx = tools.targetContext
    private val id = "video-test"
    private val before = runBlocking { Store.get(ctx) }

    /** One of the test videos, copied to where Purr Widgets can read it. */
    private fun sample(name: String): Uri {
        val f = File(ctx.cacheDir, name)
        tools.context.assets.open(name).use { from -> f.outputStream().use { from.copyTo(it) } }
        return Uri.fromFile(f)
    }

    private fun fact(file: File, key: Int): String? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.path)
            return r.extractMetadata(key)
        } finally {
            r.release()
        }
    }

    private fun waitFor(what: String, seconds: Int = 20, ready: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!ready()) {
            assertTrue("Waited too long: $what", System.currentTimeMillis() < end)
            Thread.sleep(100)
        }
    }

    @Before
    fun clear() = CoverFiles.dropPending(ctx)

    @After
    fun tidy() {
        runBlocking { Store.update(ctx) { before } }
        CoverFiles.delete(ctx, id)
        CoverFiles.dropPending(ctx)
        listOf("wide.mp4", "tall.mp4", "broken.mp4").forEach { File(ctx.cacheDir, it).delete() }
    }

    @Test
    fun aLongVideoBecomesShortSmallAndSilent() = runBlocking {
        assertEquals(CoverVideo.Taken.Trimmed, CoverVideo.importPending(ctx, sample("wide.mp4")) {})
        val f = CoverFiles.pendingVideo(ctx)
        val millis = fact(f, MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
        assertTrue("lasts $millis ms", millis in 29_000..30_500)
        assertNull("has sound", fact(f, MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
        val still = CoverFiles.load(CoverFiles.pendingStill(ctx))!!
        assertEquals("960x720", "${still.width}x${still.height}")
    }

    @Test
    fun aVideoFilmedUprightStaysUprightAndIsKept() = runBlocking {
        assertEquals(CoverVideo.Taken.Whole, CoverVideo.importPending(ctx, sample("tall.mp4")) {})
        assertTrue(CoverFiles.commitPending(ctx, id))
        assertFalse(CoverFiles.pendingVideo(ctx).exists())
        assertTrue(CoverFiles.video(ctx, id).exists())
        val still = CoverFiles.load(CoverFiles.still(ctx, id))!!
        assertEquals("360x640", "${still.width}x${still.height}")
    }

    @Test
    fun aFileThatIsNotAVideoIsRefused() = runBlocking {
        val f = File(ctx.cacheDir, "broken.mp4").apply { writeText("not a video") }
        assertEquals(CoverVideo.Taken.Failed, CoverVideo.importPending(ctx, Uri.fromFile(f)) {})
        assertFalse(CoverFiles.pendingVideo(ctx).exists())
        assertFalse(CoverFiles.pendingStill(ctx).exists())
    }

    private fun find(v: View): List<VideoTexture> = when (v) {
        is VideoTexture -> listOf(v)
        is ViewGroup -> (0 until v.childCount).flatMap { find(v.getChildAt(it)) }
        else -> emptyList()
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(tools.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    private fun button(name: String, from: AccessibilityNodeInfo? = tools.uiAutomation.rootInActiveWindow): AccessibilityNodeInfo? {
        if (from == null) return null
        if (from.contentDescription == name && from.isClickable) return from
        return (0 until from.childCount).firstNotNullOfOrNull { button(name, from.getChild(it)) }
    }

    private fun tap(name: String) = waitFor("a tap on $name") { button(name)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true }

    @Test
    fun itPlaysOnlyWhileYouCanSeeIt() {
        runBlocking {
            assertEquals(CoverVideo.Taken.Whole, CoverVideo.import(ctx, sample("tall.mp4"), id) {})
            Store.update(ctx) { it.copy(covers = it.covers.plus(listOf(CoverRef(id)), System.currentTimeMillis())) }
        }
        val app: Activity = tools.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            fun <T> look(read: (List<VideoTexture>) -> T): T {
                var out: Result<T>? = null
                tools.runOnMainSync { out = runCatching { read(find(app.window.decorView)) } }
                return out!!.getOrThrow()
            }
            fun plays() = look { all -> all.size == 1 && all[0].player.let { it.showing && it.isPlaying } }
            fun rests() = look { all -> all.size == 1 && all[0].player.let { it.isOpen && !it.isPlaying } }
            fun picture() = look { it.single().getBitmap(90, 90)!! }

            waitFor("the video to show") { plays() }
            val first = picture()
            waitFor("the picture to move") { !picture().sameAs(first) }
            // Past its 3 seconds, so it has started over.
            Thread.sleep(3500)
            assertTrue("still playing", plays())

            // Under Settings it rests.
            tap("Settings")
            waitFor("the video to rest under Settings") { rests() }
            tools.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            waitFor("the video to go on after Settings") { plays() }

            // It lies under all the tabs, so it plays on while you change tab.
            val view = look { it.single() }
            tap("Transport")
            Thread.sleep(1000)
            assertTrue("the same video on another tab", plays() && look { it.single() === view })

            // In the background it lets go of the player, and comes back.
            tools.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            waitFor("the player to be let go") { look { all -> all.none { it.player.isOpen } } }
            shell("am start -n ${ctx.packageName}/com.thangkieu.purrlook.MainActivity")
            waitFor("the video to come back") { plays() }
        } finally {
            tools.runOnMainSync { app.finish() }
        }
    }
}
