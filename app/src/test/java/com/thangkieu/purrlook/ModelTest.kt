package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Chart
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.core.backdrop
import com.thangkieu.purrlook.core.withBackdrop
import com.thangkieu.purrlook.core.Watchlist
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test fun buildOneListMovesIntoTheFirstWatchlist() {
        val old = """{"watchlist":["VUAA.L","D05.SI"],"smallTicker":"D05.SI"}"""
        val st = json.decodeFromString(AppState.serializer(), old).migrated()
        assertEquals(1, st.watchlists.size)
        assertEquals(listOf("VUAA.L", "D05.SI"), st.watchlists[0].symbols)
        assertTrue(st.watchlist.isEmpty())
        assertEquals(ThemeMode.System, st.themeMode)
    }

    @Test fun aFreshInstallStartsWithVuaa() {
        assertEquals(listOf("VUAA.L"), AppState().migrated().watchlists.single().symbols)
    }

    @Test fun savedListsStayAsTheyAre() {
        val st = AppState(watchlists = listOf(Watchlist("a", "US", listOf("VOO")), Watchlist("b", "Vietnam", listOf("FPT.VN", "VOO"))))
        val again = json.decodeFromString(AppState.serializer(), json.encodeToString(AppState.serializer(), st.migrated())).migrated()
        assertEquals(st.watchlists, again.watchlists)
        assertEquals(listOf("VOO", "FPT.VN"), again.symbols)
        assertEquals("Vietnam", again.list("b")?.name)
    }

    @Test fun themeModeFollowsThePhoneOnlyOnSystem() {
        assertTrue(ThemeMode.System.isDark(true))
        assertTrue(ThemeMode.Dark.isDark(false))
        assertEquals(false, ThemeMode.Light.isDark(true))
    }

    @Test fun chartKeepsYesterdaysCloseInView() {
        val p = Chart.plot(listOf(10.0, 11.0, 12.0), previousClose = 8.0, w = 100f, h = 50f)!!
        assertEquals(0f, p.xs.first(), 0.001f)
        assertEquals(100f, p.xs.last(), 0.001f)
        assertEquals(0f, p.ys.last(), 0.001f) // the high is at the top
        assertEquals(50f, p.baseY!!, 0.001f) // yesterday's close is the low, at the bottom
        assertEquals(1, p.direction)
    }

    @Test fun chartNeedsTwoPoints() {
        assertNull(Chart.plot(listOf(1.0), null, 10f, 10f))
        val flat = Chart.plot(listOf(5.0, 5.0), null, 10f, 10f)
        assertNotNull(flat)
        assertEquals(0, flat!!.direction)
    }

    @Test fun thinningKeepsBothEnds() {
        val pts = (0 until 200).map { it.toDouble() }
        val t = Chart.thin(pts, 50)
        assertEquals(50, t.size)
        assertEquals(0.0, t.first(), 0.0)
        assertEquals(199.0, t.last(), 0.0)
    }

    @Test fun nearMeWidgetUsesTheStopsFoundForYourSpot() {
        val stop = com.thangkieu.purrlook.core.Stop("28009", "Jurong East Int")
        val st = AppState(
            places = listOf(com.thangkieu.purrlook.core.Place("home", "Home")),
            widgetPlace = mapOf(7 to AppState.NEAR_ME),
            nearStops = listOf(stop),
        )
        assertEquals("Near me", st.placeFor(7)?.name)
        assertEquals(listOf(stop), st.placeFor(7)?.stops)
        assertEquals("Home", st.placeFor(8)?.name)
    }

    @Test fun eachWidgetKeepsItsOwnStyleAndOthersFollowTheApp() {
        val st = AppState(themeMode = ThemeMode.Dark, fill = true, slideAuto = true, shuffle = false)
            .copy(widgetStyle = mapOf(7 to com.thangkieu.purrlook.core.WidgetStyle(look = ThemeMode.Light, seeThrough = true, fill = false, auto = false, shuffle = true)))
        assertEquals(ThemeMode.Light, st.lookFor(7))
        assertEquals(com.thangkieu.purrlook.core.Backdrop.SeeThrough, st.backdropFor(7))
        assertEquals(false, st.fillFor(7))
        assertEquals(false, st.autoFor(7))
        assertEquals(true, st.shuffleFor(7))
        assertEquals(ThemeMode.Dark, st.lookFor(8))
        assertEquals(com.thangkieu.purrlook.core.Backdrop.Solid, st.backdropFor(8))
        assertEquals(true, st.fillFor(8))
        val back = Json { ignoreUnknownKeys = true }.decodeFromString<AppState>(Json.encodeToString(AppState.serializer(), st))
        assertEquals(st.widgetStyle, back.widgetStyle)
        assertTrue(st.withoutWidgets(listOf(7)).widgetStyle.isEmpty())
    }

    @Test fun backgroundChoiceRoundTrips() {
        val base = com.thangkieu.purrlook.core.WidgetStyle()
        for (b in com.thangkieu.purrlook.core.Backdrop.entries) {
            assertEquals(b, base.withBackdrop(b).backdrop)
        }
    }
}
