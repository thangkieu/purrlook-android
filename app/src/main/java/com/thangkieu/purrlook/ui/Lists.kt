package com.thangkieu.purrlook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.thangkieu.purrlook.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The app's one snackbar, above the tab bar, for "Removed … Undo". */
val LocalSnackbar = staticCompositionLocalOf { SnackbarHostState() }

/** Says what was removed, with Undo for a few seconds. */
fun CoroutineScope.offerUndo(snackbar: SnackbarHostState, message: String, undo: suspend () -> Unit) {
    launch {
        snackbar.currentSnackbarData?.dismiss()
        val result = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) undo()
    }
}

/**
 * A screen with Material's large top bar: the title starts big and shrinks into the bar as you scroll.
 * [subtitle] sits under the title. The settings gear is always the last button unless [settings] is false.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurrScreen(
    title: String,
    subtitle: String? = null,
    navigation: @Composable () -> Unit = {},
    settings: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val openSettings = LocalOpenSettings.current
    val c = MaterialTheme.colorScheme
    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        containerColor = c.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subtitle != null) {
                            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
                navigationIcon = navigation,
                actions = {
                    actions()
                    if (settings) {
                        IconButton(onClick = openSettings) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = c.onSurfaceVariant)
                        }
                    }
                },
                windowInsets = WindowInsets(0),
                colors = TopAppBarDefaults.largeTopAppBarColors(containerColor = c.background, scrolledContainerColor = c.surfaceContainer),
                scrollBehavior = behavior,
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            content = content,
        )
    }
}

/**
 * A row you swipe from right to left to remove. The red fills the whole row, top to bottom.
 * [onDelete] returns false to keep the row, for instance while a dialog asks first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToDelete(key: Any, onDelete: () -> Boolean, content: @Composable () -> Unit) {
    key(key) {
        val remove by rememberUpdatedState(onDelete)
        val state = rememberSwipeToDismissBoxState(
            confirmValueChange = { value -> value == SwipeToDismissBoxValue.EndToStart && remove() },
            positionalThreshold = { it * 0.35f },
        )
        val c = MaterialTheme.colorScheme
        SwipeToDismissBox(
            state = state,
            enableDismissFromStartToEnd = false,
            backgroundContent = {
                Row(
                    Modifier.fillMaxSize().background(c.error).padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text("Remove", style = MaterialTheme.typography.labelLarge, color = c.onError)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = c.onError)
                }
            },
        ) {
            Box(Modifier.fillMaxWidth().background(c.surfaceContainerLowest)) { content() }
        }
    }
}

/** Where a drag is: which row, and how far it has moved from its place. */
private class DragState {
    var order by mutableStateOf(listOf<String>())
    var dragging by mutableStateOf<String?>(null)
    var offset by mutableFloatStateOf(0f)
    val heights = HashMap<String, Int>()
    /** The order as saved, kept up to date each time the list draws. */
    var latest: List<String> = emptyList()
}

/**
 * A list of rows on one card, edge to edge. Swipe a row left to remove it ([onDelete] null turns that off),
 * hold the ⋮⋮ handle on its right and drag to move it, tap it for [onClick]. Moving saves through
 * [onReorder] with the new order of keys when you let go.
 */
@Composable
fun <T> ReorderList(
    items: List<T>,
    key: (T) -> String,
    onReorder: (List<String>) -> Unit,
    onDelete: ((T) -> Boolean)?,
    onClick: ((T) -> Unit)? = null,
    row: @Composable (T) -> Unit,
) {
    val drag = remember { DragState() }
    val haptics = LocalHapticFeedback.current
    val byKey = items.associateBy(key)
    val incoming = items.map(key)
    drag.latest = incoming
    val save by rememberUpdatedState(onReorder)
    val shown = if (drag.dragging != null) drag.order.filter { it in byKey } else incoming
    val c = MaterialTheme.colorScheme

    fun finish() {
        val moved = drag.order
        drag.dragging = null
        drag.offset = 0f
        if (moved != drag.latest) save(moved)
    }

    Column(Modifier.fillMaxWidth()) {
        shown.forEachIndexed { i, k ->
            val item = byKey[k] ?: return@forEachIndexed
            key(k) {
                val lifted = drag.dragging == k
                Column(
                    Modifier
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (lifted) drag.offset else 0f
                            shadowElevation = if (lifted) 8.dp.toPx() else 0f
                        }
                        .onSizeChanged { drag.heights[k] = it.height },
                ) {
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = c.outlineVariant)
                    val body = @Composable {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (lifted) c.surfaceContainerHigh else c.surfaceContainerLowest)
                                .then(if (onClick != null) Modifier.clickable { onClick(item) } else Modifier)
                                .heightIn(min = 56.dp)
                                .padding(start = 16.dp, end = if (items.size > 1) 4.dp else 16.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f)) { row(item) }
                            if (items.size > 1) {
                                Box(
                                    Modifier
                                        .size(44.dp)
                                        .pointerInput(k) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    drag.order = drag.latest
                                                    drag.dragging = k
                                                    drag.offset = 0f
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onDrag = { change, amount ->
                                                    change.consume()
                                                    drag.offset += amount.y
                                                    val at = drag.order.indexOf(k)
                                                    if (drag.offset > 0 && at < drag.order.lastIndex) {
                                                        val next = drag.order[at + 1]
                                                        val h = drag.heights[next] ?: 0
                                                        if (h > 0 && drag.offset > h / 2f) {
                                                            drag.order = drag.order.toMutableList().apply { add(at + 1, removeAt(at)) }
                                                            drag.offset -= h
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    } else if (drag.offset < 0 && at > 0) {
                                                        val prev = drag.order[at - 1]
                                                        val h = drag.heights[prev] ?: 0
                                                        if (h > 0 && -drag.offset > h / 2f) {
                                                            drag.order = drag.order.toMutableList().apply { add(at - 1, removeAt(at)) }
                                                            drag.offset += h
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                },
                                                onDragEnd = { finish() },
                                                onDragCancel = { finish() },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(painterResource(R.drawable.ic_drag), contentDescription = "Hold and drag to move", tint = c.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (onDelete != null) SwipeToDelete(k, onDelete = { onDelete(item) }) { body() } else body()
                }
            }
        }
    }
}

/** A sheet with one list to put in order, for the chips rows (watchlists and places). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ReorderSheet(title: String, items: List<T>, key: (T) -> String, label: (T) -> String, onReorder: (List<String>) -> Unit, onClose: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
            Hint("Hold ⋮⋮ and drag. The order shows on the app and the widget's arrows.", Modifier.padding(horizontal = 24.dp))
            ListCard(Modifier.padding(horizontal = 16.dp)) {
                ReorderList(items, key, onReorder, onDelete = null) { Text(label(it), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { onClose() } }) { Text("Done") }
            }
        }
    }
}

/** The white card a list sits on, clipped so swipes and drags stay inside its round corners. */
@Composable
fun ListCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.material3.Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        content = content,
    )
}
