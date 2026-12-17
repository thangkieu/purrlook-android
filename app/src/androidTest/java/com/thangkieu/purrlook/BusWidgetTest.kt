package com.thangkieu.purrlook

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.ViewFlipper
import androidx.glance.appwidget.updateAll
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.purrlook.core.BusService
import com.thangkieu.purrlook.core.Place
import com.thangkieu.purrlook.core.Stop
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.TransitWidget
import com.thangkieu.purrlook.widgets.TransitWidgetReceiver
import com.thangkieu.purrlook.work.Kind
import com.thangkieu.purrlook.work.Refresh
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * A bus widget in a real widget host: favourites first, an arriving bus's row blinking, times lined up on
 * the right, the spinner on ↻, and a tap on a row highlighting it.
 */
class BusWidgetTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val manager = AppWidgetManager.getInstance(ctx)
    private lateinit var host: AppWidgetHost
    private lateinit var view: AppWidgetHostView
    private var id = 0

    @Before
    fun setUp() {
        inst.runOnMainSync {
            host = AppWidgetHost(ctx, 4343)
            host.startListening()
        }
        id = host.allocateAppWidgetId()
        val now = System.currentTimeMillis()
        runBlocking {
            Store.update(ctx) { st ->
                st.copy(
                    places = st.places.filterNot { it.id == "bw_test" } +
                        Place("bw_test", "Test stop", stops = listOf(Stop("99999", "Test stop"))),
                    widgetPlace = st.widgetPlace + (id to "bw_test"),
                    arrivals = st.arrivals + ("99999" to listOf(
                        BusService("10", arrivals = listOf(now + 3 * 60_000)),
                        BusService("66", arrivals = listOf(now + 20_000, now + 5 * 60_000)),
                        BusService("143", arrivals = listOf(now + 12 * 60_000)),
                    )),
                    favBuses = listOf("66"),
                    busMark = st.busMark - id,
                    refreshing = emptyMap(),
                    transitUpdatedAt = now,
                )
            }
        }
        assertTrue(
            "Couldn't place a widget; run `adb shell appwidget grantbind --package ${ctx.packageName}` first",
            manager.bindAppWidgetIdIfAllowed(id, ComponentName(ctx, TransitWidgetReceiver::class.java)),
        )
        manager.updateAppWidgetOptions(id, Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 320)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 260)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 260)
        })
        val activity = inst.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        inst.runOnMainSync {
            view = host.createView(ctx, id, manager.getAppWidgetInfo(id))
            activity.addContentView(view, FrameLayout.LayoutParams(900, 800))
        }
        runBlocking { TransitWidget().updateAll(ctx) }
    }

    @After
    fun tearDown() {
        inst.runOnMainSync { host.deleteAppWidgetId(id); host.stopListening() }
    }

    private fun <T> onMain(read: () -> T): T {
        var out: T? = null
        inst.runOnMainSync { out = read() }
        @Suppress("UNCHECKED_CAST")
        return out as T
    }

    private fun waitFor(what: String, timeoutMs: Long = 10_000, check: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (check()) return true
            Thread.sleep(100)
        }
        Log.i(TAG, "Gave up waiting for $what; texts=${texts()}")
        return false
    }

    private fun walk(v: View, out: MutableList<View>) {
        out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), out)
    }

    private fun all(): List<View> = mutableListOf<View>().also { walk(view, it) }

    /** Texts on show, top to bottom as the views are laid out. */
    private fun texts(): List<String> = onMain { all().filterIsInstance<TextView>().filter { it.isShown }.map { it.text.toString() } }

    /** The row view that holds a bus number: the nearest parent that takes taps. */
    private fun rowOf(no: String): View? {
        var v: View? = all().filterIsInstance<TextView>().first { it.text.toString() == no }
        while (v != null && !v.hasOnClickListeners()) v = v.parent as? View
        return v
    }

    @Test
    fun favouriteComesFirstAndArrBlinksTheWholeRow() {
        assertTrue("buses drawn: ${texts()}", waitFor("buses") { texts().containsAll(listOf("10", "66", "143")) })
        val t = texts()
        Log.i(TAG, "texts=$t")
        assertTrue("66 is a favourite, so it comes before 10: $t", t.indexOf("66") < t.indexOf("10"))
        assertTrue("favourite star shown: $t", "★" in t)
        val flips = onMain { all().filterIsInstance<ViewFlipper>() }
        assertEquals("one blinking band, for the arriving bus only", 1, flips.size)
        val flip = flips.single()
        val (flipWidth, rowWidth) = onMain { flip.width to rowOf("66")!!.width }
        Log.i(TAG, "band width=$flipWidth row width=$rowWidth")
        assertTrue("band spans the row: $flipWidth vs $rowWidth", rowWidth > 0 && flipWidth >= rowWidth - 2)
        val first = onMain { flip.displayedChild }
        assertTrue("band switched", waitFor("a flip", 3000) { onMain { flip.displayedChild } != first })
    }

    @Test
    fun timesEndAtTheSameRightEdge() {
        assertTrue("buses drawn: ${texts()}", waitFor("buses") { texts().containsAll(listOf("10", "66", "143")) })
        val edges = onMain {
            all().filterIsInstance<TextView>()
                .filter { it.isShown && (it.text.endsWith("min") || it.text.startsWith("Arr")) }
                .map { tv ->
                    val at = IntArray(2).also { tv.getLocationInWindow(it) }
                    val right = at[0] + tv.totalPaddingLeft + (tv.layout?.getLineRight(0) ?: 0f)
                    tv.text.toString() to right
                }
        }
        Log.i(TAG, "time right edges=$edges")
        assertEquals("three time texts: $edges", 3, edges.size)
        val spread = edges.maxOf { it.second } - edges.minOf { it.second }
        assertTrue("times end together: $edges", spread <= 2f)
        val rowRight = onMain {
            val row = rowOf("10")!!
            IntArray(2).also { row.getLocationInWindow(it) }[0] + row.width
        }
        assertTrue("times sit at the row's right side: $edges row ends $rowRight", rowRight - edges.first().second < 30)
    }

    @Test
    fun spinnerShowsWhileBusesRefresh() {
        assertTrue("buses drawn: ${texts()}", waitFor("buses") { texts().contains("10") })
        fun spinners() = onMain { all().filterIsInstance<ProgressBar>().count { it.isShown } }
        assertEquals("no spinner at rest", 0, spinners())
        runBlocking { Refresh.busy(ctx, Kind.Buses) }
        assertTrue("spinner while refreshing", waitFor("spinner") { spinners() == 1 })
        runBlocking { Refresh.done(ctx, Kind.Buses); TransitWidget().updateAll(ctx) }
        assertTrue("spinner gone after", waitFor("no spinner") { spinners() == 0 })
    }

    @Test
    fun tapOnARowHighlightsIt() {
        assertTrue("both buses drawn: ${texts()}", waitFor("buses") { texts().containsAll(listOf("10", "66")) })
        val clicked = onMain {
            val v = rowOf("10")
            Log.i(TAG, "row view: $v")
            v != null && v !== view && v.performClick()
        }
        assertTrue("the row takes taps", clicked)
        val marked = waitFor("highlight saved") { runBlocking { Store.get(ctx) }.busMark[id] == "99999|10" }
        assertTrue("row highlighted: ${runBlocking { Store.get(ctx) }.busMark}", marked)
        // A second tap clears it.
        Thread.sleep(1500)
        onMain { rowOf("10")?.performClick() }
        assertTrue("highlight cleared", waitFor("highlight cleared") { runBlocking { Store.get(ctx) }.busMark[id] == null })
    }

    companion object {
        private const val TAG = "BusWidgetTest"
    }
}
