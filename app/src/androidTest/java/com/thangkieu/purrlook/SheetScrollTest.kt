package com.thangkieu.purrlook

import android.util.Log
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.ui.LocalSheetPull
import com.thangkieu.purrlook.ui.ScrollSheet
import com.thangkieu.purrlook.ui.SheetPull
import com.thangkieu.purrlook.ui.sheetScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Jay's steps for a bottom sheet with a long list: swipe, let go, and quickly swipe the same way again.
 * The second swipe should keep scrolling the list, and never pull the sheet closed.
 */
@OptIn(ExperimentalMaterial3Api::class)
class SheetScrollTest {
    @get:Rule val rule = createComposeRule()

    private lateinit var scroll: ScrollState
    private lateinit var sheet: SheetState
    private val closed = mutableStateOf(false)

    private var pull: SheetPull? = null

    /**
     * A sheet like Buses near me when [nearby] is true: it opens short while stops are found, then fills
     * up to three quarters of the screen, its rows can be tapped, and the times redraw every second.
     */
    private fun show(nearby: Boolean = false) {
        rule.setContent {
            sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            scroll = remember { ScrollState(0) }
            var rows by remember { mutableIntStateOf(if (nearby) 2 else 120) }
            var now by remember { mutableLongStateOf(0L) }
            if (nearby) LaunchedEffect(Unit) {
                delay(300)
                rows = 40
                delay(300)
                rows = 120
                repeat(30) {
                    delay(1_000)
                    now += 1
                }
            }
            if (!closed.value) {
                ScrollSheet(onDismissRequest = { closed.value = true }, sheetState = sheet, containerColor = androidx.compose.ui.graphics.Color.White) {
                    pull = LocalSheetPull.current
                    val max = (LocalConfiguration.current.screenHeightDp * 0.75f).dp
                    Column(Modifier.fillMaxWidth().then(if (nearby) Modifier.heightIn(max = max) else Modifier).testTag("list").sheetScroll(scroll)) {
                        repeat(rows) { Text("Row $it · ${now % 60} min", Modifier.fillMaxWidth().clickable { }.padding(16.dp)) }
                    }
                }
            }
        }
        rule.waitForIdle()
        if (nearby) {
            Thread.sleep(900)
            rule.waitForIdle()
        }
    }

    private val list get() = rule.onNodeWithTag("list")

    /** A finger stroke over the middle of the list: up = finger moves up (scrolls further down the list). */
    private fun stroke(up: Boolean, millis: Long) = list.performTouchInput {
        val h = height.toFloat()
        val a = Offset(centerX, centerY + h * 0.25f)
        val b = Offset(centerX, centerY - h * 0.25f)
        if (up) swipe(a, b, millis) else swipe(b, a, millis)
    }

    private fun settle() {
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }

    private fun assertStillOpen(step: String) {
        settle()
        Log.i(TAG, "$step: closed=${closed.value} sheet=${if (closed.value) "-" else sheet.currentValue} scroll=${scroll.value}")
        assertFalse("$step: the sheet closed", closed.value)
        assertEquals("$step: the sheet moved", SheetValue.Expanded, sheet.currentValue)
        assertEquals("$step: the sheet was left pulled down", 0f, pull?.offset ?: 0f, 0.5f)
    }

    @Test
    fun quickSecondSwipeUpKeepsScrolling() {
        show()
        rule.mainClock.autoAdvance = false
        stroke(up = true, millis = 60)
        rule.mainClock.advanceTimeBy(48)
        val before = scroll.value
        stroke(up = true, millis = 60)
        assertStillOpen("swipe up twice")
        val h = list.fetchSemanticsNode().size.height
        Log.i(TAG, "swipe up twice: before second=$before after=${scroll.value} list height=$h")
        assertTrue("swipe up twice: the second swipe didn't scroll (from $before to ${scroll.value})", scroll.value > before + h / 4)
    }

    @Test
    fun quickSecondSwipeDownWhileMovingKeepsSheetOpen() {
        show()
        stroke(up = true, millis = 300)
        stroke(up = true, millis = 300)
        settle()
        Thread.sleep(600)
        rule.mainClock.autoAdvance = false
        stroke(up = false, millis = 60)
        rule.mainClock.advanceTimeBy(48)
        stroke(up = false, millis = 60)
        assertStillOpen("swipe down twice while moving")
    }

    @Test
    fun quickSecondSwipeDownAfterReachingTopKeepsSheetOpen() {
        show()
        stroke(up = true, millis = 400)
        settle()
        Thread.sleep(600)
        stroke(up = false, millis = 60) // flicks back to the top and stops there
        settle()
        Log.i(TAG, "after flick to top: scroll=${scroll.value}")
        stroke(up = false, millis = 120)
        assertStillOpen("swipe down again at the top")
    }

    @Test
    fun dragDownFromRestingTopStillCloses() {
        show()
        Thread.sleep(600)
        stroke(up = false, millis = 400)
        settle()
        Log.i(TAG, "drag down from the top: closed=${closed.value}")
        assertTrue("a drag down from the top didn't close the sheet", closed.value)
    }

    @Test
    fun nearby_quickSecondSwipeUpKeepsScrolling() {
        show(nearby = true)
        rule.mainClock.autoAdvance = false
        stroke(up = true, millis = 60)
        rule.mainClock.advanceTimeBy(48)
        val before = scroll.value
        stroke(up = true, millis = 60)
        assertStillOpen("swipe up twice")
        val h = list.fetchSemanticsNode().size.height
        Log.i(TAG, "swipe up twice: before second=$before after=${scroll.value} list height=$h")
        assertTrue("swipe up twice: the second swipe didn't scroll (from $before to ${scroll.value})", scroll.value > before + h / 4)
    }

    @Test
    fun nearby_quickSecondSwipeDownWhileMovingKeepsSheetOpen() {
        show(nearby = true)
        stroke(up = true, millis = 300)
        stroke(up = true, millis = 300)
        settle()
        Thread.sleep(600)
        rule.mainClock.autoAdvance = false
        stroke(up = false, millis = 60)
        rule.mainClock.advanceTimeBy(48)
        stroke(up = false, millis = 60)
        assertStillOpen("swipe down twice while moving")
    }

    @Test
    fun nearby_quickSecondSwipeDownAfterReachingTopKeepsSheetOpen() {
        show(nearby = true)
        stroke(up = true, millis = 400)
        settle()
        Thread.sleep(600)
        stroke(up = false, millis = 60) // flicks back to the top and stops there
        settle()
        Log.i(TAG, "after flick to top: scroll=${scroll.value}")
        stroke(up = false, millis = 120)
        assertStillOpen("swipe down again at the top")
    }

    @Test
    fun nearby_dragDownFromRestingTopStillCloses() {
        show(nearby = true)
        Thread.sleep(600)
        stroke(up = false, millis = 400)
        settle()
        Log.i(TAG, "drag down from the top: closed=${closed.value}")
        assertTrue("a drag down from the top didn't close the sheet", closed.value)
    }

    @Test
    fun shortPullSpringsBack() {
        show(nearby = true)
        Thread.sleep(600)
        list.performTouchInput { swipe(Offset(centerX, centerY - 40f), Offset(centerX, centerY + 40f), 600) }
        assertStillOpen("short pull")
    }

    private companion object {
        const val TAG = "SheetScrollTest"
    }
}
