package com.thangkieu.purrlook

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.core.Watchlist
import com.thangkieu.purrlook.core.WidgetStyle
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.StocksWidgetReceiver
import com.thangkieu.purrlook.work.Kind
import com.thangkieu.purrlook.work.Refresh
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** A stock widget in a real widget host: ↻ turns into a spinner while a refresh you started runs, and back. */
class StockWidgetBusyTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val manager = AppWidgetManager.getInstance(ctx)
    private lateinit var host: AppWidgetHost
    private lateinit var view: AppWidgetHostView
    private var id = 0

    @Before
    fun setUp() {
        inst.runOnMainSync {
            host = AppWidgetHost(ctx, 4444)
            host.startListening()
        }
        id = host.allocateAppWidgetId()
        runBlocking {
            Store.update(ctx) { st ->
                st.copy(
                    watchlists = st.watchlists.ifEmpty { listOf(Watchlist("sw_test", "Test", listOf("VUAA.L"))) },
                    // A set look, so the spinner's chip is coloured by hand as well.
                    widgetStyle = st.widgetStyle + (id to WidgetStyle(look = ThemeMode.Dark)),
                    refreshing = emptyMap(),
                )
            }
        }
        assertTrue(
            "Couldn't place a widget",
            manager.bindAppWidgetIdIfAllowed(id, ComponentName(ctx, StocksWidgetReceiver::class.java)),
        )
        val activity = inst.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        inst.runOnMainSync {
            view = host.createView(ctx, id, manager.getAppWidgetInfo(id))
            activity.addContentView(view, FrameLayout.LayoutParams(700, 400))
        }
        runBlocking { StocksWidgetReceiver.refreshCards(ctx) }
    }

    @After
    fun tearDown() {
        inst.runOnMainSync { host.deleteAppWidgetId(id); host.stopListening() }
        runBlocking { Store.update(ctx) { it.copy(refreshing = emptyMap(), widgetStyle = it.widgetStyle - id) } }
    }

    private fun shown(viewId: Int): Boolean {
        var out = false
        inst.runOnMainSync { out = view.findViewById<View>(viewId)?.isShown == true }
        return out
    }

    private fun waitFor(what: String, check: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + 8000
        while (System.currentTimeMillis() < end) {
            if (check()) return true
            Thread.sleep(100)
        }
        Log.i("StockWidgetBusyTest", "Gave up waiting for $what")
        return false
    }

    @Test
    fun refreshTurnsIntoASpinnerAndBack() {
        assertTrue("refresh shown at rest", waitFor("refresh") { shown(R.id.refresh) && !shown(R.id.refresh_busy) })
        runBlocking { Refresh.busy(ctx, Kind.Stocks) }
        assertTrue("spinner while refreshing", waitFor("spinner") { shown(R.id.refresh_busy) && !shown(R.id.refresh) })
        runBlocking { Refresh.done(ctx, Kind.Stocks); StocksWidgetReceiver.refreshCards(ctx) }
        assertTrue("refresh back after", waitFor("refresh back") { shown(R.id.refresh) && !shown(R.id.refresh_busy) })
    }
}
