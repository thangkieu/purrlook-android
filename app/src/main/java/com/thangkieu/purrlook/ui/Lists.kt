package com.thangkieu.purrlook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
 * A tab in the Purr suite's look: the painted cover with the cat, then a big Nunito title with
 * [subtitle] under it, [actions] and the settings mark on its right. A page with [navigation] (a back
 * button) has no cover. [night] paints Lịch âm's night sky; [coverOverlay] draws on the cover.
 */
@Composable
fun PurrScreen(
    title: String,
    subtitle: String? = null,
    navigation: (@Composable () -> Unit)? = null,
    settings: Boolean = true,
    night: Boolean = false,
    coverOverlay: @Composable BoxScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val openSettings = LocalOpenSettings.current
    val c = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(c.background).verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
    ) {
        // A tab opens with the painted cover; a page inside a tab (an album) has a back button instead.
        if (navigation == null) {
            PurrCover(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), night = night, overlay = coverOverlay)
        }
        Row(
            Modifier.fillMaxWidth().padding(start = if (navigation == null) 20.dp else 4.dp, end = 8.dp, top = if (navigation == null) 10.dp else 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navigation?.invoke()
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            actions()
            if (settings) {
                IconButton(onClick = openSettings) {
                    Icon(painterResource(R.drawable.ic_settings_sliders), contentDescription = "Settings", tint = c.onSurface)
                }
            }
        }
        content()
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

/**
 * Material's bottom sheet, opened all the way, with a title and the app's padding. [content] gets a
 * close function that slides the sheet down before [onClose] runs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurrSheet(
    title: String,
    onClose: () -> Unit,
    subtitle: String? = null,
    scroll: Boolean = true,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onClose() } }
    val body: @Composable ColumnScope.() -> Unit = {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (scroll) Modifier.sheetScroll(rememberScrollState()) else Modifier)
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge)
                if (subtitle != null) Hint(subtitle, Modifier.padding(top = 4.dp))
            }
            content(close)
        }
    }
    val color = MaterialTheme.colorScheme.surfaceContainerLow
    if (scroll) ScrollSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = color, content = body)
    else ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = color, content = body)
}

/** The main button at the foot of a sheet, full width. [danger] paints it red. */
@Composable
fun SheetButton(text: String, onClick: () -> Unit, enabled: Boolean = true, danger: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = if (danger) ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onError) else ButtonDefaults.buttonColors(),
    ) { Text(text) }
}

/** Asks before something is deleted: a title, one line on what goes, then Keep and the red button. */
@Composable
fun ConfirmSheet(title: String, text: String, confirm: String, onConfirm: () -> Unit, onClose: () -> Unit) {
    PurrSheet(title, onClose, subtitle = text) { close ->
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = close, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Keep") }
            Button(
                onClick = { onConfirm(); close() },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Text(confirm) }
        }
    }
}

/** Names a new list, place or album, or renames one. The keyboard opens with the sheet. */
@Composable
fun NameSheet(title: String, initial: String, placeholder: String, onSave: (String) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    PurrSheet(title, onClose) { close ->
        val save: () -> Unit = {
            if (name.isNotBlank()) {
                onSave(name.trim())
                close()
            }
        }
        OutlinedTextField(
            colors = fieldColors(),
            shape = FieldShape,
            value = name,
            onValueChange = { name = it },
            singleLine = true,
            placeholder = { Text(placeholder) },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
        )
        SheetButton("Save", onClick = save, enabled = name.isNotBlank())
    }
}

/** Where a chip drag is: which chip, how far it has moved, and each chip's width. */
private class ChipDrag {
    var order by mutableStateOf(listOf<String>())
    var dragging by mutableStateOf<String?>(null)
    var offset by mutableFloatStateOf(0f)
    val widths = HashMap<String, Int>()
    var latest: List<String> = emptyList()
}

/**
 * A row of chips that scrolls sideways. Hold a chip and drag it left or right to move it; the new
 * order saves through [onReorder] when you let go. [trailing] sits after the chips, like New list.
 */
@Composable
fun <T> ReorderChips(
    items: List<T>,
    key: (T) -> String,
    onReorder: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
    chip: @Composable (T) -> Unit,
) {
    val drag = remember { ChipDrag() }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val gap = with(density) { 8.dp.toPx() }
    val byKey = items.associateBy(key)
    val incoming = items.map(key)
    drag.latest = incoming
    val save by rememberUpdatedState(onReorder)
    val shown = if (drag.dragging != null) drag.order.filter { it in byKey } else incoming

    fun finish() {
        val moved = drag.order
        drag.dragging = null
        drag.offset = 0f
        if (moved != drag.latest) save(moved)
    }

    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        shown.forEach { k ->
            val item = byKey[k] ?: return@forEach
            key(k) {
                val lifted = drag.dragging == k
                Box(
                    Modifier
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer {
                            translationX = if (lifted) drag.offset else 0f
                            scaleX = if (lifted) 1.06f else 1f
                            scaleY = if (lifted) 1.06f else 1f
                        }
                        .onSizeChanged { drag.widths[k] = it.width }
                        .then(
                            if (items.size < 2) Modifier
                            else Modifier.pointerInput(k) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        drag.order = drag.latest
                                        drag.dragging = k
                                        drag.offset = 0f
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        drag.offset += amount.x
                                        val at = drag.order.indexOf(k)
                                        if (drag.offset > 0 && at < drag.order.lastIndex) {
                                            val w = (drag.widths[drag.order[at + 1]] ?: 0) + gap
                                            if (w > gap && drag.offset > w / 2f) {
                                                drag.order = drag.order.toMutableList().apply { add(at + 1, removeAt(at)) }
                                                drag.offset -= w
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        } else if (drag.offset < 0 && at > 0) {
                                            val w = (drag.widths[drag.order[at - 1]] ?: 0) + gap
                                            if (w > gap && -drag.offset > w / 2f) {
                                                drag.order = drag.order.toMutableList().apply { add(at - 1, removeAt(at)) }
                                                drag.offset += w
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    },
                                    onDragEnd = { finish() },
                                    onDragCancel = { finish() },
                                )
                            },
                        ),
                ) { chip(item) }
            }
        }
        trailing()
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
