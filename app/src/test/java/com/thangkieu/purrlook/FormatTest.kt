package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Album
import com.thangkieu.purrlook.core.BusGrid
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.Geo
import com.thangkieu.purrlook.core.Place
import com.thangkieu.purrlook.core.Slides
import com.thangkieu.purrlook.core.Stop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.util.Locale

class FormatTest {
    @Test fun pricesUseCentsExceptDong() {
        assertEquals("112.48", Format.price(112.48, "USD"))
        assertEquals("1,234.50", Format.price(1234.5, "SGD"))
        assertEquals("128,500", Format.price(128500.0, "VND"))
    }

    @Test fun percentShowsDirectionWithSymbols() {
        assertEquals("▲ 0.62%", Format.percent(0.617))
        assertEquals("▼ 0.18%", Format.percent(-0.18))
        assertEquals("0.00%", Format.percent(0.001))
        assertEquals("–", Format.percent(null))
    }

    @Test fun symbolsAndMarkets() {
        assertEquals("FPT", Format.shortSymbol("FPT.VN"))
        assertEquals("VUAA.L", Format.shortSymbol("VUAA.L"))
        assertEquals("HOSE", Format.market("FPT.VN"))
        assertEquals("SGX", Format.market("D05.SI"))
        assertEquals("US", Format.market("VOO"))
    }

    @Test fun arrivals() {
        val now = 1_000_000_000L
        assertEquals("Arr", Format.minutesUntil(now + 20_000, now))
        assertEquals("4 min", Format.minutesUntil(now + 4 * 60_000 + 5_000, now))
        assertEquals("2 · 9 min", Format.arrivalsShort(listOf(now + 2 * 60_000, now + 9 * 60_000, now + 20 * 60_000), now))
        assertEquals("Arr · 7 min", Format.arrivalsShort(listOf(now + 10_000, now + 7 * 60_000), now))
        assertEquals("–", Format.arrivalsShort(listOf(now - 5 * 60_000), now))
    }

    @Test fun clockInSingapore() {
        // 2026-12-16 06:41 UTC is 2:41 PM in Singapore.
        assertEquals("2:41 PM", Format.clock(1_797_403_260_000L, ZoneId.of("Asia/Singapore"), Locale.US))
    }

    @Test fun nearestAndSearch() {
        val stops = listOf(
            Stop("28009", "Jurong East Int", "Jurong East St 12", 1.3334, 103.7422),
            Stop("01012", "Hotel Grand Pacific", "Victoria St", 1.2966, 103.8526),
            Stop("28011", "Jurong East Stn", "Jurong Gateway Rd", 1.3341, 103.7425),
        )
        val near = Geo.nearest(stops, 1.3335, 103.7423, count = 2)
        assertEquals(listOf("28009", "28011"), near.map { it.first.code })
        assertEquals(listOf("28009", "28011"), Geo.search(stops, "jurong east").map { it.code })
        assertEquals(listOf("01012"), Geo.search(stops, "01012").map { it.code })
    }

    @Test fun nearMeKeepsCloseStopsAndAlwaysTheClosest() {
        val stops = listOf(
            Stop("28009", "Jurong East Int", "", 1.3334, 103.7422),
            Stop("28011", "Jurong East Stn", "", 1.3341, 103.7425),
            Stop("01012", "Hotel Grand Pacific", "", 1.2966, 103.8526),
        )
        // Beside Jurong East: both Jurong stops, not the one in town.
        assertEquals(listOf("28009", "28011"), Geo.around(stops, 1.3335, 103.7423).map { it.code })
        // Far from every stop: still the closest one.
        assertEquals(listOf("28009"), Geo.around(stops, 1.30, 103.70).map { it.code })
    }

    @Test fun shuffleIsStableForASeed() {
        val photos = (1..10).map { "p$it.jpg" }
        assertEquals(Slides.order(photos, true, 7), Slides.order(photos, true, 7))
        assertEquals(photos, Slides.order(photos, false, 7))
    }

    @Test fun pageDotsShowAWindowThatMovesWithThePhoto() {
        assertEquals(Slides.Dots(5, 2), Slides.dots(2, 5))
        assertEquals(Slides.Dots(0, 0), Slides.dots(0, 0))
        // 14 photos, 7 dots: the lit dot stays in the middle until the ends.
        assertEquals(Slides.Dots(7, 0), Slides.dots(0, 14))
        assertEquals(Slides.Dots(7, 3), Slides.dots(5, 14))
        assertEquals(Slides.Dots(7, 6), Slides.dots(13, 14))
        assertEquals(Slides.Dots(7, 5), Slides.dots(12, 14))
    }

    @Test fun stopsSitSideBySideAndStackWhereThereIsRoom() {
        val h = { s: String -> BusGrid.Heading(s) }
        val b = { s: String -> BusGrid.Bus(s) }
        val groups = listOf(
            "Stop A" to listOf("2", "12", "33", "51"),
            "Stop B" to listOf("7"),
            "Stop C" to emptyList(),
            "Stop D" to listOf("10", "14", "16", "36"),
        )
        // A goes left, B right; B is shorter, so D stacks under B and is cut to what fits.
        val cols = BusGrid.columns(groups, cols = 2, maxLines = 5, headings = true)
        assertEquals(listOf(h("Stop A"), b("2"), b("12"), b("33"), b("51")), cols[0])
        assertEquals(listOf(h("Stop B"), b("7"), h("Stop D"), b("10"), b("14")), cols[1])
        assertEquals(7, BusGrid.shown(cols))
        // No room for a name and a bus: the stop is left out.
        val tight = BusGrid.columns(groups, cols = 1, maxLines = 6, headings = true)
        assertEquals(listOf(h("Stop A"), b("2"), b("12"), b("33"), b("51")), tight[0])
        // One stop: no names, buses run down the left column, then the right.
        val one = BusGrid.columns(listOf("Stop A" to listOf("2", "12", "33")), cols = 2, maxLines = 2, headings = false)
        assertEquals(listOf(listOf(b("2"), b("12")), listOf(b("33"))), one)
    }

    @Test fun widgetsFallBackToTheFirstPlaceAndAlbum() {
        val state = AppState(
            places = listOf(Place("home", "Home"), Place("work", "Office")),
            albums = listOf(Album("fav", "Favourites"), Album("fam", "Family")),
            widgetPlace = mapOf(5 to "work"),
            widgetAlbum = mapOf(6 to "missing"),
        )
        assertEquals("Office", state.placeFor(5)?.name)
        assertEquals("Home", state.placeFor(9)?.name)
        assertEquals("Favourites", state.albumFor(6)?.name)
    }

    @Test fun placeNamesWhereATickerTrades() {
        assertEquals("London", Format.place("VUAA.L"))
        assertEquals("Singapore", Format.place("D05.SI"))
        assertEquals("Vietnam", Format.place("FPT.VN"))
        assertEquals("US", Format.place("VOO"))
    }
}
