package com.thangkieu.purrlook

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import com.thangkieu.purrlook.ui.PillBar
import com.thangkieu.purrlook.ui.PurrlookTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The ink pill in the bottom bar glides to the tapped tab in one go, without stopping on the way. */
class TabGlideTest {
    @get:Rule val rule = createComposeRule()

    private var tab by mutableIntStateOf(3)

    private fun pill() = rule.onNodeWithTag("tab-pill").getUnclippedBoundsInRoot().left.value

    /** Where the pill is on each frame for half a second after switching to [to]. */
    private fun glide(to: Int): List<Float> {
        rule.runOnUiThread { tab = to }
        return List(32) {
            rule.mainClock.advanceTimeByFrame()
            pill()
        }
    }

    @Test
    fun pillGlidesWithoutStalling() {
        rule.setContent { PurrlookTheme(dark = false) { Box { PillBar(tab) { tab = it } } } }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false

        listOf(0 to "Stocks", 2 to "Transport", 3 to "Lịch âm").forEach { (to, name) ->
            val start = pill()
            val path = glide(to)
            val end = rule.onNodeWithContentDescription(name).getUnclippedBoundsInRoot().left.value
            assertEquals("pill ends on $name", end, path.last(), 1.5f)

            val done = path.map { (it - start) / (end - start) }
            // The first frames only start the animation. From then on it moves on every frame until it's nearly there.
            val moving = done.drop(3).takeWhile { it < 0.9f }
            moving.zipWithNext().forEach { (a, b) -> assertTrue("pill stopped on the way to $name: $done", b > a) }
            assertTrue("pill took too long to reach $name: $done", done[18] > 0.9f)
        }
    }
}
