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
import android.widget.TextView
import androidx.glance.appwidget.updateAll
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.purrlook.core.HeatReading
import com.thangkieu.purrlook.core.TempReading
import com.thangkieu.purrlook.core.WArea
import com.thangkieu.purrlook.core.WDay
import com.thangkieu.purrlook.core.WPeriod
import com.thangkieu.purrlook.core.Weather
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.WeatherWidget
import com.thangkieu.purrlook.widgets.WeatherWidgetReceiver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The weather widget in a real widget host, small and tall, with saved sample weather (no network). */
class WeatherWidgetTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val manager = AppWidgetManager.getInstance(ctx)
    private lateinit var host: AppWidgetHost
    private lateinit var view: AppWidgetHostView
    private var id = 0

    private fun place(width: Int, height: Int) {
        inst.runOnMainSync {
            host = AppWidgetHost(ctx, 4545)
            host.startListening()
        }
        id = host.allocateAppWidgetId()
        val now = System.currentTimeMillis()
        runBlocking {
            Store.update(ctx) { st ->
                st.copy(
                    widgetArea = st.widgetArea + (id to "Tampines"),
                    refreshing = emptyMap(),
                    weather = Weather(
                        areas = listOf(WArea("Tampines", 1.345, 103.944), WArea("Bishan", 1.3508, 103.839)),
                        nowcast = mapOf("Tampines" to "Showers", "Bishan" to "Cloudy"),
                        nowcastEnd = now + 90 * 60_000,
                        low = 25, high = 33,
                        periods = listOf(
                            WPeriod(now - 3_600_000, "now", mapOf("east" to "Cloudy", "central" to "Cloudy")),
                            WPeriod(now + 3 * 3_600_000, "later", mapOf("east" to "Thundery Showers", "central" to "Showers")),
                        ),
                        days = listOf(WDay("Tuesday", "Thundery Showers", 25, 33), WDay("Wednesday", "Showers", 24, 32)),
                        heat = listOf(HeatReading("Tampines", "Tampines", 1.3524, 103.9435, 31.2, "Moderate")),
                        temps = listOf(TempReading("East", 1.36, 103.95, 31.4)),
                        updatedAt = now,
                    ),
                )
            }
        }
        assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(ctx, WeatherWidgetReceiver::class.java)))
        manager.updateAppWidgetOptions(id, Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
        })
        val activity = inst.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        inst.runOnMainSync {
            view = host.createView(ctx, id, manager.getAppWidgetInfo(id))
            activity.addContentView(view, FrameLayout.LayoutParams(1000, 1100))
        }
        runBlocking { WeatherWidget().updateAll(ctx) }
    }

    @After
    fun tearDown() {
        inst.runOnMainSync { host.deleteAppWidgetId(id); host.stopListening() }
    }

    private fun texts(): List<String> {
        val out = mutableListOf<String>()
        inst.runOnMainSync {
            fun walk(v: View) {
                if (v is TextView && v.isShown) out += v.text.toString()
                if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(view)
        }
        return out
    }

    private fun waitFor(what: String, check: (List<String>) -> Boolean): Boolean {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            if (check(texts())) return true
            Thread.sleep(150)
        }
        Log.i(TAG, "Gave up waiting for $what; texts=${texts()}")
        return false
    }

    @Test
    fun smallShowsRainAndHeat() {
        place(150, 150)
        assertTrue("small widget: ${texts()}", waitFor("small") { t -> "Tampines" in t && "Showers" in t && t.any { it.startsWith("Heat: Moderate") } })
        Log.i(TAG, "small texts=${texts()}")
    }

    @Test
    fun tallShowsTodayAndTheNextDays() {
        place(340, 420)
        assertTrue("tall widget: ${texts()}", waitFor("tall") { t ->
            "Showers" in t && "31°" in t && "Today 25–33°" in t && t.any { it.startsWith("Heat: Moderate · WBGT 31") } &&
                "Next 4 days" in t && "Tue" in t && "Thundery showers" in t
        })
        Log.i(TAG, "tall texts=${texts()}")
    }

    companion object {
        private const val TAG = "WeatherWidgetTest"
    }
}
