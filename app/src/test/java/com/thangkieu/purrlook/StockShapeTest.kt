package com.thangkieu.purrlook

import com.thangkieu.purrlook.widgets.StockShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StockShapeTest {
    @Test fun oneTickerIsOneCardAtEverySize() {
        listOf(110, 160, 250, 400).forEach { w -> assertEquals("width $w", StockShape.Single, StockShape.of(1, w)) }
    }

    @Test fun shapesByCountAndWidth() {
        assertEquals(StockShape.Empty, StockShape.of(0, 300))
        assertEquals(StockShape.Pair, StockShape.of(2, 300))
        assertEquals(StockShape.Single, StockShape.of(2, 150))
        assertEquals(StockShape.Split, StockShape.of(3, 300))
        assertEquals(StockShape.Rows, StockShape.of(3, 220))
        assertEquals(StockShape.Single, StockShape.of(5, 150))
    }

    // Switching from a two-ticker list to a one-ticker list showed the old two columns: the launcher
    // replays updates onto the views it already has. Every part one shape adds must be cleared each draw.
    @Test fun everyDrawClearsWhatAnotherListAdded() {
        listOf(R.id.pair, R.id.rows, R.id.split_gap, R.id.single, R.id.chart_side)
            .forEach { assertTrue(StockShape.HIDDEN_EACH_DRAW.contains(it)) }
        listOf(R.id.pair, R.id.rows).forEach { assertTrue(StockShape.EMPTIED_EACH_DRAW.contains(it)) }
    }
}
