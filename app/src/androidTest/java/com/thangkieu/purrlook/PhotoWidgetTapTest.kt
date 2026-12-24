package com.thangkieu.purrlook

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import android.view.View
import android.widget.AdapterViewFlipper
import android.widget.FrameLayout
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.purrlook.core.Album
import com.thangkieu.purrlook.core.WidgetStyle
import com.thangkieu.purrlook.data.Photos
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.PhotoWidgetProvider
import com.thangkieu.purrlook.widgets.Widgets
import com.thangkieu.purrlook.work.Kind
import com.thangkieu.purrlook.work.Refresh
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Puts a photo widget in a real widget host on the device, the way a home screen does, then taps it.
 * The widget is set to "On tap", so only taps move it on.
 */
class PhotoWidgetTapTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val manager = AppWidgetManager.getInstance(ctx)
    private lateinit var host: AppWidgetHost
    private lateinit var view: AppWidgetHostView
    private var id = 0

    private val big = (1..4).map { "tap_test_big_$it.png" }
    private val small = (1..2).map { "tap_test_small_$it.png" }

    @Before
    fun setUp() {
        (big + small).forEachIndexed { i, name ->
            val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.rgb(40 * i, 255 - 30 * i, 120))
            Photos.file(ctx, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        inst.runOnMainSync {
            host = AppWidgetHost(ctx, 4242)
            host.startListening()
        }
        id = host.allocateAppWidgetId()
        runBlocking {
            Store.update(ctx) { st ->
                st.copy(
                    albums = st.albums.filterNot { it.id.startsWith("tap_test") } +
                        Album("tap_test_big", "Big", big) + Album("tap_test_small", "Small", small),
                    widgetAlbum = st.widgetAlbum + (id to "tap_test_big"),
                    widgetStyle = st.widgetStyle + (id to WidgetStyle(auto = false, shuffle = false)),
                )
            }
        }
        assertTrue(
            "Couldn't place a widget; run `adb shell appwidget grantbind --package ${ctx.packageName}` first",
            manager.bindAppWidgetIdIfAllowed(id, ComponentName(ctx, PhotoWidgetProvider::class.java)),
        )
        val activity = inst.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        inst.runOnMainSync {
            view = host.createView(ctx, id, manager.getAppWidgetInfo(id))
            activity.addContentView(view, FrameLayout.LayoutParams(600, 600))
        }
        runBlocking { PhotoWidgetProvider.updateAll(ctx) }
    }

    @After
    fun tearDown() {
        inst.runOnMainSync { host.deleteAppWidgetId(id); host.stopListening() }
    }

    /** Purr Widgets redraws its widgets 0.8 s after any change while the app is open; let that finish first. */
    private fun settle() = Thread.sleep(2500)

    private fun <T> onMain(read: () -> T): T {
        var out: T? = null
        inst.runOnMainSync { out = read() }
        @Suppress("UNCHECKED_CAST")
        return out as T
    }

    /** Call only on the main thread. */
    private fun flipper(): AdapterViewFlipper? = view.findViewById(R.id.flipper)
    private fun count(): Int = onMain { flipper()?.adapter?.count ?: -1 }
    private fun shown(): Int = onMain { flipper()?.displayedChild ?: -1 }

    private fun waitFor(what: String, timeoutMs: Long = 8000, check: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (check()) return
            Thread.sleep(100)
        }
        Log.i(TAG, "Gave up waiting for $what: count=${count()} shown=${shown()}")
    }

    /** Taps the photo on show, as a finger would, and reports which photo shows afterwards. */
    private fun tap(): Int {
        val before = shown()
        val hit = onMain {
            val photo = flipper()?.currentView?.findViewById<View>(R.id.photo)
            photo?.performClick() ?: false
        }
        waitFor("photo $before to change") { shown() != before }
        Thread.sleep(500)
        val after = shown()
        Log.i(TAG, "tap: click handled=$hit, before=$before after=$after count=${count()}")
        return after
    }

    @Test
    fun eachTapShowsTheNextPhoto() {
        waitFor("4 photos") { count() == 4 }
        assertEquals("photos in the widget", 4, count())
        assertEquals("first photo on show", 0, shown())
        assertEquals("after tap 1", 1, tap())
        assertEquals("after tap 2", 2, tap())
        assertEquals("after tap 3", 3, tap())
        assertEquals("after tap 4 it goes round", 0, tap())
    }

    @Test
    fun tapsStillWorkAfterTheAlbumChanges() {
        waitFor("4 photos") { count() == 4 }
        assertEquals("after tap 1", 1, tap())
        runBlocking {
            Store.update(ctx) { it.copy(widgetAlbum = it.widgetAlbum + (id to "tap_test_small")) }
            PhotoWidgetProvider.refresh(ctx)
        }
        waitFor("the other album") { count() == 2 }
        settle()
        assertEquals("photos after switching album", 2, count())
        val now = shown()
        assertEquals("tap after switching album", (now + 1) % 2, tap())
        assertEquals("second tap after switching album", now, tap())
    }

    @Test
    fun tapsStillWorkAfterPhotosAreAdded() {
        waitFor("4 photos") { count() == 4 }
        assertEquals("after tap 1", 1, tap())
        runBlocking {
            Store.update(ctx) { st ->
                st.copy(albums = st.albums.map { if (it.id == "tap_test_big") it.copy(photos = big + small) else it })
            }
            PhotoWidgetProvider.refresh(ctx)
        }
        waitFor("6 photos") { count() == 6 }
        settle()
        assertEquals("photos after adding", 6, count())
        val now = shown()
        assertEquals("tap after adding photos", (now + 1) % 6, tap())
        assertEquals("second tap after adding photos", (now + 2) % 6, tap())
    }

    /** Jay's report: refreshing another widget changed the photo. A stock or bus refresh now leaves it alone. */
    @Test
    fun otherRefreshesLeaveThePhotoOnShow() {
        waitFor("4 photos") { count() == 4 }
        settle()
        assertEquals("after tap 1", 1, tap())
        assertEquals("after tap 2", 2, tap())
        runBlocking {
            Refresh.busy(ctx, Kind.Stocks)
            Refresh.busy(ctx, Kind.Buses)
            // New prices and buses saved while the app is open, then the redraw a refresh ends with.
            Store.update(ctx) { it.copy(quotesUpdatedAt = System.currentTimeMillis(), transitUpdatedAt = System.currentTimeMillis()) }
            Refresh.done(ctx, Kind.All)
            Widgets.redraw(ctx, Kind.All)
        }
        settle()
        assertEquals("photo kept after refreshes", 2, shown())
        assertEquals("taps still move on", 3, tap())
    }

    companion object {
        const val TAG = "PhotoWidgetTapTest"
    }
}
