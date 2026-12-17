package com.thangkieu.purrlook.ui

import android.os.SystemClock
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity

/**
 * A scrolling column inside a bottom sheet that doesn't drag the sheet along by accident.
 *
 * The Material 3 sheet takes whatever movement the list has left over once it reaches its top or
 * bottom, so a quick flick back to the top, or a second swipe while the list is still moving, pulls
 * the sheet down or stops the list. Here the list keeps all of its own movement. The sheet only
 * follows a drag that starts while the list is already resting at the top.
 */
@Composable
fun Modifier.sheetScroll(state: ScrollState): Modifier {
    val guard = remember(state) { SheetScrollGuard(state) }
    return this
        .pointerInput(guard) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.any { it.changedToDownIgnoreConsumed() }) guard.onDown()
                }
            }
        }
        .nestedScroll(guard)
        .verticalScroll(state)
}

internal class SheetScrollGuard(
    private val state: ScrollState,
    private val clock: () -> Long = SystemClock::uptimeMillis,
) : NestedScrollConnection {
    private var lastMove = Long.MIN_VALUE / 2
    private var sheetMayMove = true
    private var sheetMoved = false

    /** A finger went down: the sheet may follow this drag only if the list is at the top and has been still for a moment. */
    fun onDown() {
        sheetMayMove = state.value == 0 && !state.isScrollInProgress && clock() - lastMove >= SETTLE_MS
        sheetMoved = false
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (consumed.y != 0f) lastMove = clock()
        // Hand a drag down to the sheet only on a drag that started at the top with the list still.
        if (sheetMayMove && available.y > 0f && source == NestedScrollSource.UserInput) {
            sheetMoved = true
            return Offset.Zero
        }
        return Offset(0f, available.y)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        // The sheet settles (open or closed) after a drag it followed; any other leftover fling stays with the list.
        return if (sheetMoved) Velocity.Zero else Velocity(0f, available.y)
    }

    companion object {
        /** How long the list has to be still at the top before a drag down can move the sheet. */
        const val SETTLE_MS = 400L
    }
}
