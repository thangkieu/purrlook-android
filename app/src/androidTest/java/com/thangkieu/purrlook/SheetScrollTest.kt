package com.thangkieu.purrlook

import android.util.Log
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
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
import com.thangkieu.purrlook.ui.sheetScroll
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

    private fun show() {
        rule.setContent {
            sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            scroll = remember { ScrollState(0) }
            if (!closed.value) {
                ModalBottomSheet(onDismissRequest = { closed.value = true }, sheetState = sheet) {
                    Column(Modifier.fillMaxWidth().testTag("list").sheetScroll(scroll)) {
                        repeat(120) { Text("Row $it", Modifier.padding(16.dp)) }
                    }
                }
            }
        }
        rule.waitForIdle()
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

    private companion object {
        const val TAG = "SheetScrollTest"
    }
}
