package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.CoverChange
import com.thangkieu.purrlook.core.CoverRef
import com.thangkieu.purrlook.core.CoverSettings
import com.thangkieu.purrlook.core.Covers
import com.thangkieu.purrlook.core.dragged
import com.thangkieu.purrlook.core.frame
import com.thangkieu.purrlook.ui.seedFromPixels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class CoversTest {
    private val zone = ZoneId.of("Asia/Singapore")
    private fun at(h: Int, m: Int, day: Int = 24) = LocalDateTime.of(2026, 12, day, h, m).atZone(zone).toInstant().toEpochMilli()
    private val three = CoverSettings(listOf(CoverRef("a"), CoverRef("b"), CoverRef("c")), shownId = "a")

    @Test fun thePaintedCatShowsUntilYouAddACover() {
        assertNull(CoverSettings().shown)
        val s = CoverSettings().plus(listOf(CoverRef("a"), CoverRef("b")), 5)
        assertEquals("a", s.shown?.id)
        assertEquals(5, s.changedAt)
        assertSame(s, s.plus(emptyList(), 9))
    }

    @Test fun pickingThePaintedCatKeepsYourCovers() {
        val s = three.showing(Covers.PAINTED, 0)
        assertNull(s.shown)
        assertEquals(3, s.list.size)
        // It doesn't take turns with them either.
        val turns = s.copy(change = CoverChange.Open)
        assertSame(turns, turns.nextIfDue(1, opened = true))
        assertEquals("a", s.without("c").showing("a", 0).shown?.id)
        assertNull(s.without("a").shown)
    }

    @Test fun removingTheOneOnShowMovesToTheNext() {
        assertEquals("b", three.without("a").shown?.id)
        assertEquals("a", three.without("b").shown?.id)
        assertEquals("a", three.showing("c", 0).without("c").shown?.id)
        val none = three.without("a").without("b").without("c")
        assertNull(none.shown)
        // The next one you add shows, also after the painted cat was picked.
        assertEquals("d", none.plus(listOf(CoverRef("d")), 0).shown?.id)
    }

    @Test fun coversTakeTurns() {
        val s = three.copy(change = CoverChange.Open)
        assertEquals("b", s.nextIfDue(1, opened = true).shown?.id)
        assertEquals("a", s.showing("c", 0).nextIfDue(1, opened = true).shown?.id)
        assertSame(s, s.nextIfDue(1, opened = false))
        val one = CoverSettings(listOf(CoverRef("a")), change = CoverChange.Open)
        assertSame(one, one.nextIfDue(1, opened = true))
    }

    @Test fun changesWhenDue() {
        fun due(mode: CoverChange, from: Long, now: Long, opened: Boolean = false) = Covers.isDue(mode, from, now, opened, zone)
        assertFalse(due(CoverChange.Off, 0, at(9, 0), opened = true))
        assertTrue(due(CoverChange.Open, at(9, 0), at(9, 1), opened = true))
        assertFalse(due(CoverChange.Open, at(9, 0), at(23, 0)))
        assertFalse(due(CoverChange.Hour, at(9, 0), at(9, 59)))
        assertTrue(due(CoverChange.Hour, at(9, 0), at(10, 0)))
        // Midnight in your own time zone, not 24 hours.
        assertFalse(due(CoverChange.Day, at(0, 5), at(23, 55)))
        assertTrue(due(CoverChange.Day, at(23, 55), at(0, 5, day = 25)))
    }

    @Test fun theCoverIsAlwaysFilled() {
        for ((w, h) in listOf(900 to 1700, 1700 to 900)) for (x in listOf(0f, 0.5f, 1f)) for (y in listOf(0f, 0.4f, 1f)) for (z in listOf(1f, 2.5f)) {
            val f = CoverRef("a", z, x, y).frame(w, h, 358f, 152f)
            assertTrue(f.left <= 0f && f.top <= 0f)
            assertTrue(f.left + f.width >= 357.9f && f.top + f.height >= 151.9f)
        }
    }

    @Test fun draggingMovesTheCoverAndStopsAtItsEdge() {
        fun CoverRef.top() = frame(900, 1700, 358f, 152f).top
        fun CoverRef.drag(dy: Float) = dragged(900, 1700, 358f, 152f, 0f, dy, 1f)
        val start = CoverRef("a", y = 0.5f)
        val moved = start.drag(30f)
        assertEquals(start.top() + 30f, moved.top(), 0.1f)
        val far = moved.drag(5000f)
        assertEquals(0f, far.top(), 0.1f)
        // Coming back from the edge starts at once.
        assertEquals(-10f, far.drag(-10f).top(), 0.1f)
        assertEquals(4f, start.dragged(900, 1700, 358f, 152f, 0f, 0f, 9f).zoom, 0f)
    }

    @Test fun paleAndDarkPicturesGetTheShadeTheyNeed() {
        assertEquals(0.5f, Covers.shadeNeeded(IntArray(640) { 0xFF000000.toInt() }), 0.001f)
        assertTrue(Covers.shadeNeeded(IntArray(640) { 0xFFFFFFFF.toInt() }) > 0.6f)
    }

    private fun CoverSettings.ids() = list.joinToString("") { it.id }

    @Test fun movingACoverKeepsTheOneOnShow() {
        assertEquals("bca", three.moved("a", 2).ids())
        assertEquals("cab", three.moved("c", 0).ids())
        assertEquals("acb", three.moved("b", 99).ids())
        assertSame(three, three.moved("b", 1))
        assertSame(three, three.moved("x", 1))
        // Never picked one, so the first shows; it still does after moving.
        assertEquals("a", three.copy(shownId = null).moved("a", 2).shown?.id)
        assertNull(three.showing(Covers.PAINTED, 0).moved("a", 2).shown)
    }

    @Test fun undoPutsACoverBackWhereItWas() {
        for (id in listOf("a", "b", "c")) for (show in listOf("a", "b", "c", Covers.PAINTED)) {
            val s = three.showing(show, 0)
            assertEquals(s, s.without(id).back(s.removal(id)!!, 0))
        }
        // All removed one by one, then brought back newest first.
        for (show in listOf("b", Covers.PAINTED)) {
            var s = three.showing(show, 0)
            val gone = listOf("b", "a", "c").map { id -> s.removal(id)!!.also { s = s.without(id) } }
            assertEquals(three.showing(show, 0), gone.reversed().fold(s) { now, r -> now.back(r, 0) })
        }
        assertNull(three.removal("x"))
        assertSame(three, three.back(three.removal("a")!!, 0))
        val full = CoverSettings(List(Covers.MAX) { CoverRef("$it") })
        assertSame(full, full.back(three.removal("a")!!, 0))
    }

    @Test fun coversWithoutTheirPictureAreDropped() {
        assertSame(three, three.only(setOf("a", "b", "c")))
        assertEquals("b", three.only(setOf("b", "c")).shown?.id)
        assertNull(three.only(emptySet()).shown)
    }

    @Test fun aDragLandsOnTheNearestTile() {
        fun place(x: Float, y: Float) = Covers.place(x, y, 100f, 10f, 3)
        assertEquals(0, place(-20f, -5f))
        assertEquals(1, place(150f, 50f))
        assertEquals(5, place(900f, 160f))
        assertEquals(6, place(50f, 270f))
    }

    @Test fun onlyTheAppNoticesANewCover() {
        val s = AppState(covers = three)
        assertTrue(s.sameOnWidgets(AppState()))
        assertFalse(s.copy(fill = false).sameOnWidgets(AppState()))
    }

    @Test fun theAppColourFollowsThePicture() {
        val blue = seedFromPixels(IntArray(640) { 0xFF1E90FF.toInt() })
        assertTrue((blue and 0xFF) > ((blue shr 16) and 0xFF))
        val orange = seedFromPixels(IntArray(640) { 0xFFE08030.toInt() })
        assertTrue(((orange shr 16) and 0xFF) > (orange and 0xFF))
    }
}
