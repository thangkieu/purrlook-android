package com.thangkieu.purrlook.ui

import android.os.SystemClock
import androidx.compose.animation.core.animate
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * How far the sheet has been pulled down by hand, in pixels, and what happens when the finger lets go.
 *
 * The sheet's own swipe handling is switched off in [ScrollSheet], because Material's sheet reads every
 * scroll in the list before the list does: when the sheet sits even slightly off its resting place it
 * takes upward swipes and flings for itself, and the list stops scrolling. Here the sheet only moves
 * when this object moves it.
 */
class SheetPull internal constructor(
    private val scope: CoroutineScope,
    private val closeAfter: Float,
    private val flingToClose: Float,
    private val close: () -> Unit,
) {
    var offset by mutableFloatStateOf(0f)
        private set
    private var closing = false

    /** The finger moved the sheet by [dy] (down is positive); returns how much of it the sheet took. */
    fun drag(dy: Float): Float {
        if (closing) return dy
        val next = (offset + dy).coerceAtLeast(0f)
        val used = next - offset
        offset = next
        return used
    }

    /** The finger let go, moving at [velocity] px/s (down is positive): close, or spring back. */
    fun release(velocity: Float) {
        if (closing || offset == 0f) return
        if (offset > closeAfter || velocity > flingToClose) {
            closing = true
            close()
        } else {
            scope.launch { animate(offset, 0f) { v, _ -> offset = v } }
        }
    }
}

val LocalSheetPull = staticCompositionLocalOf<SheetPull?> { null }

/**
 * Material's bottom sheet for content that scrolls with [sheetScroll]. The list keeps every scroll and
 * fling; a drag down that starts while the list rests at its top pulls the sheet, and letting go far
 * enough (or fast enough) closes it. The handle at the top pulls the sheet too. Tapping outside and Back
 * still close it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScrollSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    containerColor: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismissRequest)
    val density = LocalDensity.current
    val pull = remember(sheetState) {
        SheetPull(
            scope = scope,
            closeAfter = with(density) { 96.dp.toPx() },
            flingToClose = with(density) { 1000.dp.toPx() },
            close = { scope.launch { sheetState.hide() }.invokeOnCompletion { dismiss() } },
        )
    }
    CompositionLocalProvider(LocalSheetPull provides pull) {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            modifier = Modifier.graphicsLayer { translationY = pull.offset },
            sheetState = sheetState,
            containerColor = containerColor,
            sheetGesturesEnabled = false,
            dragHandle = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .draggable(
                            state = rememberDraggableState { pull.drag(it) },
                            orientation = Orientation.Vertical,
                            onDragStopped = { v -> pull.release(v) },
                        ),
                    contentAlignment = Alignment.Center,
                ) { BottomSheetDefaults.DragHandle() }
            },
            content = content,
        )
    }
}

/**
 * A scrolling column inside a [ScrollSheet] that never drags the sheet by accident: the list keeps all
 * of its own movement, and only a drag down that starts while the list is already resting at the top
 * pulls the sheet.
 */
@Composable
fun Modifier.sheetScroll(state: ScrollState): Modifier {
    val pull = LocalSheetPull.current
    val guard = remember(state, pull) { SheetScrollGuard(state, pull) }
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
    private val pull: SheetPull?,
    private val clock: () -> Long = SystemClock::uptimeMillis,
) : NestedScrollConnection {
    private var lastMove = Long.MIN_VALUE / 2
    private var sheetMayMove = true

    /** A finger went down: the sheet may follow this drag only if the list is at the top and has been still for a moment. */
    fun onDown() {
        sheetMayMove = state.value == 0 && !state.isScrollInProgress && clock() - lastMove >= SETTLE_MS
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        // While the sheet is pulled down, moving the finger back up raises the sheet before the list scrolls.
        if (pull != null && pull.offset > 0f && available.y < 0f && source == NestedScrollSource.UserInput) {
            return Offset(0f, pull.drag(available.y))
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (consumed.y != 0f) lastMove = clock()
        if (pull != null && sheetMayMove && available.y > 0f && source == NestedScrollSource.UserInput) {
            return Offset(0f, pull.drag(available.y))
        }
        // Everything else the list didn't use is dropped, so nothing above the list moves.
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (pull != null && pull.offset > 0f) {
            pull.release(available.y)
            return available
        }
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = Velocity(0f, available.y)

    companion object {
        /** How long the list has to be still at the top before a drag down can move the sheet. */
        const val SETTLE_MS = 400L
    }
}
