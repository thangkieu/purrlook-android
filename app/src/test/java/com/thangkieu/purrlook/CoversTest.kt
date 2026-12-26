package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backup
import com.thangkieu.purrlook.core.CoverChange
import com.thangkieu.purrlook.core.CoverRef
import com.thangkieu.purrlook.core.Covers
import com.thangkieu.purrlook.core.dragged
import com.thangkieu.purrlook.core.frame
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
    private val three = AppState(covers = listOf(CoverRef("a"), CoverRef("b"), CoverRef("c")), coverId = "a")

    @Test fun thePaintedCatShowsUntilYouAddACover() {
        assertNull(AppState().cover)
        val s = AppState().withCovers(listOf(CoverRef("a"), CoverRef("b")), 5)
        assertEquals("a", s.cover?.id)
        assertEquals(5, s.coverChangedAt)
        assertSame(s, s.withCovers(emptyList(), 9))
    }

    @Test fun pickingThePaintedCatKeepsYourCovers() {
        val s = three.showingCover(Covers.PAINTED, 0)
        assertNull(s.cover)
        assertEquals(3, s.covers.size)
        // It doesn't take turns with them either.
        val turns = s.copy(coverChange = CoverChange.Open)
        assertSame(turns, turns.nextCoverIfDue(1, opened = true))
        assertEquals("a", s.withoutCover("c").showingCover("a", 0).cover?.id)
        assertNull(s.withoutCover("a").cover)
    }

    @Test fun removingTheOneOnShowMovesToTheNext() {
        assertEquals("b", three.withoutCover("a").cover?.id)
        assertEquals("a", three.withoutCover("b").cover?.id)
        assertEquals("a", three.showingCover("c", 0).withoutCover("c").cover?.id)
        val none = three.withoutCover("a").withoutCover("b").withoutCover("c")
        assertNull(none.cover)
        // The next one you add shows, also after the painted cat was picked.
        assertEquals("d", none.withCovers(listOf(CoverRef("d")), 0).cover?.id)
    }

    @Test fun coversTakeTurns() {
        val s = three.copy(coverChange = CoverChange.Open)
        assertEquals("b", s.nextCoverIfDue(1, opened = true).cover?.id)
        assertEquals("a", s.showingCover("c", 0).nextCoverIfDue(1, opened = true).cover?.id)
        assertSame(s, s.nextCoverIfDue(1, opened = false))
        val one = AppState(covers = listOf(CoverRef("a")), coverChange = CoverChange.Open)
        assertSame(one, one.nextCoverIfDue(1, opened = true))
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

    /** The videos stay on the phone, so restoring a backup must not lose the covers already here. */
    @Test fun restoringABackupKeepsThisPhonesCovers() {
        val backup = Backup.of(AppState(), "i", 1)
        assertEquals(three.covers, backup.over(three, emptySet()).covers)
        assertEquals("a", backup.over(three, emptySet()).cover?.id)
    }
}
