package com.thangkieu.purrlook

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.thangkieu.purrlook.core.CoverRef
import com.thangkieu.purrlook.core.CoverSettings
import com.thangkieu.purrlook.core.RemovedCover
import com.thangkieu.purrlook.ui.CoverPage
import com.thangkieu.purrlook.ui.CoverSheet
import com.thangkieu.purrlook.ui.CoverShow
import com.thangkieu.purrlook.ui.PurrlookTheme
import com.thangkieu.purrlook.ui.rememberCoverHeader
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Your covers under a finger and under TalkBack: long press, the next cover, a new order, and undo. */
class CoverSheetTest {
    @get:Rule val compose = createComposeRule()

    private fun actions(name: String) =
        compose.onNodeWithContentDescription(name).fetchSemanticsNode().config.getOrElse(SemanticsActions.CustomActions) { emptyList() }

    @Test fun aLongPressOpensYourCoversAndTalkBackHasTheNextOne() {
        val did = mutableListOf<String>()
        compose.setContent {
            PurrlookTheme(false) {
                val cover = CoverShow(
                    rememberCoverHeader(), own = true, open = { did += "open" }, onTap = { did += "tap" },
                    next = { did += "next" }, tapName = "Next cover", name = "Cover, photo 1 of 2",
                )
                Box(Modifier.fillMaxSize().testTag("page")) { CoverPage(cover, rememberScrollState(), content = {}) {} }
            }
        }
        val page = compose.onNodeWithTag("page")
        page.performTouchInput { click(Offset(centerX, height * 0.1f)) }
        compose.waitForIdle()
        page.performTouchInput { longClick(Offset(centerX, height * 0.1f)) }
        // Below the picture neither does anything.
        page.performTouchInput { longClick(Offset(centerX, height * 0.8f)) }
        compose.runOnIdle { assertEquals(listOf("tap", "open"), did) }
        val next = actions("Cover, photo 1 of 2").single()
        assertEquals("Next cover", next.label)
        compose.runOnIdle { next.action() }
        assertEquals("next", did.last())
    }

    @Test fun coversMoveAndComeBack() {
        val start = CoverSettings(listOf(CoverRef("a"), CoverRef("b"), CoverRef("c")), shownId = "a")
        var s by mutableStateOf(start)
        var gone by mutableStateOf(emptyList<RemovedCover>())
        compose.setContent {
            PurrlookTheme(false) {
                CoverSheet(
                    s, onAdd = {}, onShow = { s = s.showing(it, 0) }, onPlace = {},
                    onRemove = { gone = gone + s.removal(it)!!; s = s.without(it) },
                    onChange = { s = it(s) }, onClose = {}, removed = gone.size,
                    onUndo = { s = s.back(gone.last(), 0); gone = gone.dropLast(1) },
                    onMove = { id, to -> s = s.moved(id, to) },
                )
            }
        }
        fun order() = compose.runOnIdle { s.list.joinToString("") { it.id } }
        compose.waitForIdle()

        // Screen readers move a cover with actions. The first one can't go earlier.
        assertEquals(listOf("Move later"), actions("Photo 1").map { it.label })
        val later = actions("Photo 1").single()
        compose.runOnIdle { later.action() }
        assertEquals("bac", order())

        // Held and dragged one tile to the left, onto the first of yours.
        compose.onNodeWithContentDescription("Photo 2").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveBy(Offset(-width * 0.11f, 0f)) }
            up()
        }
        assertEquals("abc", order())

        compose.onNodeWithText("Remove").performScrollTo().performClick()
        assertEquals("bc", order())
        compose.onNodeWithText("Undo").performScrollTo().performClick()
        assertEquals(start, compose.runOnIdle { s })
        compose.onNodeWithText("Undo").assertDoesNotExist()
    }
}
