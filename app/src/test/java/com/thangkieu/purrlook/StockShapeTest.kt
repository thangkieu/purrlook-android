package com.thangkieu.purrlook

import com.thangkieu.purrlook.widgets.StockLines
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
        assertEquals(StockShape.Lines, StockShape.of(2, 300))
        assertEquals(StockShape.Pair, StockShape.of(2, 220))
        assertEquals(StockShape.Single, StockShape.of(2, 150))
        assertEquals(StockShape.Lines, StockShape.of(3, 300))
        assertEquals(StockShape.Rows, StockShape.of(3, 220))
        assertEquals(StockShape.Single, StockShape.of(5, 150))
    }

    // Switching from a two-ticker list to a one-ticker list showed the old two columns: the launcher
    // replays updates onto the views it already has. Every part one shape adds must be cleared each draw.
    @Test fun everyDrawClearsWhatAnotherListAdded() {
        listOf(R.id.pair, R.id.rows, R.id.single, R.id.chart_side)
            .forEach { assertTrue(StockShape.HIDDEN_EACH_DRAW.contains(it)) }
        listOf(R.id.pair, R.id.rows).forEach { assertTrue(StockShape.EMPTIED_EACH_DRAW.contains(it)) }
    }

    private fun lines(count: Int, w: Int, h: Int, font: Float = 1f) = StockLines.of(count, w, h, font, footer = false)

    // The sizes on the design page: 201, 306 and 411dp are two, three and four cells tall.
    @Test fun rowsThatFitAtEachHeight() {
        assertEquals(listOf(6, 10, 14), listOf(201, 306, 411).map { lines(20, 375, it).shown })
        assertEquals(3, lines(3, 375, 411).shown)
        assertEquals("a very low widget still shows one", 1, lines(5, 375, 60).shown)
    }

    @Test fun shorterRowsDropTheBigPriceThenTheName() {
        assertTrue(lines(2, 375, 201).big)
        lines(4, 375, 201).let { assertTrue(it.names && !it.big) }
        lines(6, 375, 201).let { assertTrue(!it.names && !it.big) }
        assertTrue(lines(10, 375, 411).names)
    }

    @Test fun priceSitsOverChangeWhenNarrowOrBig() {
        assertTrue(lines(4, 279, 201).stacked)
        assertTrue(!lines(4, 375, 201).stacked)
        assertTrue(!lines(6, 279, 201).stacked)
    }

    @Test fun largerTextMakesRoomByShowingFewer() {
        assertTrue(lines(20, 375, 201, font = 1.3f).shown < 6)
    }

    @Test fun everyRowHasRoomForAChart() {
        for (count in 2..20) for (h in listOf(201, 306, 411)) for (w in listOf(279, 375)) {
            // ChartBitmap draws nothing under 16dp.
            assertTrue("$count at ${w}x$h", lines(count, w, h).chartHdp >= 16)
        }
    }
}
