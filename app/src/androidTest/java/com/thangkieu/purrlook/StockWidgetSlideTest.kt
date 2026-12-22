package com.thangkieu.purrlook

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.purrlook.core.Watchlist
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.StocksWidgetReceiver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The stock widget's arrows slide to the next and previous list, and the new list's name shows. */
class StockWidgetSlideTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val manager = AppWidgetManager.getInstance(ctx)
    private lateinit var host: AppWidgetHost
    private lateinit var view: AppWidgetHostView
    private var id = 0
    private var before: List<Watchlist> = emptyList()

    @Before
    fun setUp() {
        inst.runOnMainSync {
            host = AppWidgetHost(ctx, 4446)
            host.startListening()
        }
        id = host.allocateAppWidgetId()
        runBlocking {
            before = Store.get(ctx).watchlists
            Store.update(ctx) { st ->
                st.copy(watchlists = listOf(Watchlist("slide_a", "Alpha", listOf("VUAA.L", "CSPX.L")), Watchlist("slide_b", "Beta", listOf("D05.SI", "VNM.VN"))))
            }
        }
        assertTrue("Couldn't place a widget", manager.bindAppWidgetIdIfAllowed(id, ComponentName(ctx, StocksWidgetReceiver::class.java)))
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
        runBlocking { Store.update(ctx) { it.copy(watchlists = before) } }
    }

    private fun walk(v: View, out: MutableList<View>) {
        out.add(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), out)
    }

    /** The list names on screen now. */
    private fun names(): List<String> {
        val out = mutableListOf<String>()
        inst.runOnMainSync {
            val all = mutableListOf<View>().also { walk(view, it) }
            all.filter { it.id == R.id.list_name && it.isShown && it is TextView }.forEach { out.add((it as TextView).text.toString()) }
        }
        return out
    }

    private fun waitFor(what: String, check: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + 8000
        while (System.currentTimeMillis() < end) {
            if (check()) return true
            Thread.sleep(100)
        }
        Log.i("StockWidgetSlideTest", "Gave up waiting for $what; names now ${names()}")
        return false
    }

    private fun tap(action: String) {
        ctx.sendBroadcast(Intent(ctx, StocksWidgetReceiver::class.java).setAction(action).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
    }

    @Test
    fun arrowsSlideBetweenLists() {
        assertTrue("first list at rest", waitFor("Alpha") { names().any { it.contains("Alpha") } })
        tap(StocksWidgetReceiver.ACTION_NEXT)
        assertTrue("next list after →", waitFor("Beta") { val n = names(); n.any { it.contains("Beta") } && n.none { it.contains("Alpha") } })
        Thread.sleep(600)
        tap(StocksWidgetReceiver.ACTION_PREVIOUS)
        assertTrue("first list again after ←", waitFor("Alpha again") { val n = names(); n.any { it.contains("Alpha") } && n.none { it.contains("Beta") } })
    }
}
