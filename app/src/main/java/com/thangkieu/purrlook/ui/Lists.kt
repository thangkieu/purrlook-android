package com.thangkieu.purrlook.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.composed
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.draggable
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.filled.Add
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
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
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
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
 * [subtitle] under it, [actions] and the settings mark on its right. With a photo or video of your own the
 * picture fills the whole top instead, with all of that on it. A page with [navigation] (a back
 * button) has no cover. [night] paints Lịch âm's night sky; [coverOverlay] goes on the cover.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurrScreen(
    title: String,
    subtitle: String? = null,
    navigation: (@Composable () -> Unit)? = null,
    settings: Boolean = true,
    night: Boolean = false,
    coverOverlay: (@Composable () -> Unit)? = null,
    titleMenu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
    refreshing: Boolean = false,
    onPullRefresh: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val openSettings = LocalOpenSettings.current
    val c = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val cover = LocalCover.current
    val onPhoto = cover.own && navigation == null
    if (LocalTabActive.current) FollowCover(cover.header, scroll, hidden = navigation != null, extra = coverOverlay != null)
    val page = @Composable {
        if (onPhoto) CoverPage(cover, scroll, content) {
            CoverWords(cover.header, title, subtitle, titleMenu, coverOverlay) {
                PhotoButton(painterResource(R.drawable.ic_tab_photos), "Cover", cover.open)
                actions()
                if (settings) PhotoButton(painterResource(R.drawable.ic_settings_sliders), "Settings", openSettings)
            }
        } else Column(
            Modifier.fillMaxSize().background(c.background).statusBarsPadding().verticalScroll(scroll).padding(bottom = 16.dp),
        ) {
            // A tab opens with the painted cover; a page inside a tab (an album) has a back button instead.
            if (navigation == null) {
                PurrCover(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), night = night, peek = refreshing, overlay = coverOverlay)
            }
            Row(
                Modifier.fillMaxWidth().padding(start = if (navigation == null) 20.dp else 4.dp, end = 12.dp, top = if (navigation == null) 10.dp else 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                navigation?.invoke()
                Column(Modifier.weight(1f)) {
                    if (titleMenu != null) {
                        // The title is the list's name with a ⌄: tap it for the list's options.
                        var open by remember { mutableStateOf(false) }
                        Box {
                            Row(
                                Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = "$title options") { open = true },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(title, style = MaterialTheme.typography.headlineMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                Icon(painterResource(R.drawable.ic_chevron_down), contentDescription = null, tint = c.onSurface, modifier = Modifier.padding(start = 2.dp).size(26.dp))
                            }
                            DropdownMenu(expanded = open, onDismissRequest = { open = false }) { titleMenu.invoke(this) { open = false } }
                        }
                    } else {
                        Text(title, style = MaterialTheme.typography.headlineMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (subtitle != null) {
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    actions()
                    if (settings) {
                        IconButton(onClick = openSettings, modifier = Modifier.size(44.dp)) {
                            Icon(painterResource(R.drawable.ic_settings_sliders), contentDescription = "Settings", tint = c.onSurface)
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        }
    }
    if (onPullRefresh != null) {
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onPullRefresh,
            state = pull,
            modifier = Modifier.fillMaxSize(),
            indicator = { PullToRefreshDefaults.Indicator(pull, refreshing, Modifier.align(Alignment.TopCenter).statusBarsPadding()) },
        ) { page() }
    } else {
        page()
    }
}

/** The suite's round white button for a title row, like ↻ on Transport. */
@Composable
fun RoundAction(description: String, icon: androidx.compose.ui.graphics.painter.Painter, busy: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    androidx.compose.material3.FilledIconButton(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = Modifier.size(44.dp),
        colors = if (LocalOnPhoto.current) photoButtonColors() else androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
            containerColor = c.surfaceContainerLowest,
            contentColor = c.onSurface,
            disabledContainerColor = c.surfaceContainerLowest,
            disabledContentColor = if (busy) c.onSurface else c.onSurfaceVariant,
        ),
    ) {
        // ↻ spins while it works, as drafted.
        val turn = if (busy) {
            androidx.compose.animation.core.rememberInfiniteTransition(label = "spin").animateFloat(
                0f, 360f, androidx.compose.animation.core.infiniteRepeatable(tween(900, easing = androidx.compose.animation.core.LinearEasing)), label = "spin",
            ).value
        } else 0f
        Icon(icon, contentDescription = if (busy) "Refreshing" else description, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = turn })
    }
}

/** Which row's Delete button is showing, so only one shows at a time and a tap elsewhere hides it. */
class SwipeOpen {
    var key by mutableStateOf<Any?>(null)
}

/**
 * A row you swipe from right to left. It never deletes by itself: the swipe stops with a red Delete
 * button showing, and tapping that button calls [onDelete] (the list then asks to confirm). Swipe back,
 * or tap the row, to hide the button again.
 */
@Composable
fun SwipeToDelete(
    key: Any,
    onDelete: () -> Unit,
    color: Color = Color.Unspecified,
    open: SwipeOpen = remember { SwipeOpen() },
    content: @Composable () -> Unit,
) {
    key(key) {
        val c = MaterialTheme.colorScheme
        val density = LocalDensity.current
        val reveal = with(density) { 96.dp.toPx() }
        val scope = rememberCoroutineScope()
        val offset = remember { androidx.compose.animation.core.Animatable(0f) }
        val shown = open.key == key
        // Another row opened, or a tap closed this one: slide back.
        LaunchedEffect(shown) { if (!shown && offset.value != 0f) offset.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 500f)) }
        Box(Modifier.fillMaxWidth().background(c.error)) {
            Column(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(96.dp)
                    .clickable(enabled = shown, onClickLabel = "Delete") {
                        open.key = null
                        onDelete()
                    }
                    .padding(vertical = 12.dp)
                    // The bin grows in as the card moves aside.
                    .graphicsLayer {
                        val p = (-offset.value / reveal).coerceIn(0f, 1f)
                        scaleX = 0.5f + 0.5f * p
                        scaleY = 0.5f + 0.5f * p
                        alpha = p
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = c.onError)
                Text("Delete", style = MaterialTheme.typography.labelLarge, color = c.onError)
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = offset.value }
                    .background(if (color == Color.Unspecified) c.surfaceContainerLowest else color)
                    .draggable(
                        orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
                        state = androidx.compose.foundation.gestures.rememberDraggableState { d ->
                            scope.launch { offset.snapTo((offset.value + d).coerceIn(-reveal * 1.25f, 0f)) }
                        },
                        onDragStopped = { v ->
                            val stay = offset.value < -reveal / 2 || v < -800f
                            // A light spring as your finger lets go.
                            val spring = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.7f, stiffness = 500f)
                            if (stay) {
                                open.key = key
                                offset.animateTo(-reveal, spring, initialVelocity = v)
                            } else {
                                if (open.key == key) open.key = null
                                offset.animateTo(0f, spring, initialVelocity = v)
                            }
                        },
                    ),
            ) {
                content()
                // While Delete shows, a tap on the row hides it instead of opening the row.
                if (shown) Box(Modifier.matchParentSize().clickable(onClickLabel = "Hide Delete") { open.key = null }) {}
            }
        }
    }
}

/** What a list showed last time, and the items now shrinking away. */
private class ListMemo<T> {
    var prev: List<String> = emptyList()
    var prevItems: Map<String, T> = emptyMap()
    val leaving = HashMap<String, Pair<Int, T>>()
    val tick = androidx.compose.runtime.mutableIntStateOf(0)
    var firstFrame = true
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
 *
 * With [cards] each row is its own rounded card in [cardColor] (the Purr suite's pastel cards), 10 dp
 * apart: hold anywhere on a card and drag to move it, and the swipe's red stays inside its corners.
 */
@Composable
fun <T> ReorderList(
    items: List<T>,
    key: (T) -> String,
    onReorder: (List<String>) -> Unit,
    onDelete: ((T) -> Boolean)?,
    onClick: ((T) -> Unit)? = null,
    cards: Boolean = false,
    cardColor: @Composable (Int) -> Color = { MaterialTheme.colorScheme.surfaceContainerLowest },
    cardPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    overhang: androidx.compose.ui.unit.Dp = 0.dp,
    decoration: (@Composable (T, Int) -> Unit)? = null,
    confirm: ((T) -> Pair<String, String>)? = null,
    cardTint: (@Composable (T, Color) -> Color)? = null,
    row: @Composable (T) -> Unit,
) {
    val swipeOpen = remember { SwipeOpen() }
    var asking by remember { mutableStateOf<T?>(null) }
    val drag = remember { DragState() }
    val haptics = LocalHapticFeedback.current
    val byKey = items.associateBy(key)
    val incoming = items.map(key)
    drag.latest = incoming
    val save by rememberUpdatedState(onReorder)
    val shown = if (drag.dragging != null) drag.order.filter { it in byKey } else incoming
    val c = MaterialTheme.colorScheme
    val cardShape = MaterialTheme.shapes.large

    fun finish() {
        val moved = drag.order
        drag.dragging = null
        drag.offset = 0f
        if (moved != drag.latest) save(moved)
    }

    fun start(k: String) {
        drag.order = drag.latest
        drag.dragging = k
        drag.offset = 0f
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun move(k: String, dy: Float) {
        drag.offset += dy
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
    }

    // Remembers the last list, so a removed item can stay a moment to shrink away.
    val memo = remember { ListMemo<T>() }
    memo.tick.intValue
    if (drag.dragging == null) {
        memo.prev.forEachIndexed { idx, k -> if (k !in byKey && k !in memo.leaving) memo.prevItems[k]?.let { memo.leaving[k] = idx to it } }
    }
    memo.leaving.keys.removeAll { it in byKey }
    memo.prev = incoming
    memo.prevItems = byKey
    val display = if (drag.dragging != null) shown else shown.toMutableList().also { list ->
        memo.leaving.entries.sortedBy { it.value.first }.forEach { (k, v) -> list.add(v.first.coerceAtMost(list.size), k) }
    }
    LaunchedEffect(Unit) { memo.firstFrame = false }

    Column(Modifier.fillMaxWidth()) {
        display.forEachIndexed { i, k ->
            val item = byKey[k] ?: memo.leaving[k]?.second ?: return@forEachIndexed
            key(k) {
                // Cards rise in one after another when the list first shows; later ones grow in, and a removed
                // one shrinks away while the cards below slide up.
                val firstShow = remember { memo.firstFrame }
                val seen = remember { MutableTransitionState(false).apply { targetState = true } }
                val leaving = k in memo.leaving
                seen.targetState = !leaving
                LaunchedEffect(leaving, seen.isIdle) {
                    if (leaving && seen.isIdle && !seen.currentState) {
                        memo.leaving.remove(k)
                        memo.tick.intValue++
                    }
                }
                val rise = with(LocalDensity.current) { 18.dp.roundToPx() }
                AnimatedVisibility(
                    visibleState = seen,
                    enter = if (firstShow) {
                        fadeIn(tween(300, delayMillis = i * 40)) + slideInVertically(tween(300, delayMillis = i * 40, easing = FastOutSlowInEasing)) { rise }
                    } else {
                        fadeIn(tween(250)) + expandVertically(tween(250)) + scaleIn(tween(250), initialScale = 0.85f)
                    },
                    exit = fadeOut(tween(220)) + shrinkVertically(tween(260)) + scaleOut(tween(220), targetScale = 0.85f),
                ) {
                val lifted = drag.dragging == k
                // The colour follows the card's place in the saved list, so a card keeps its colour while it moves.
                val base = if (cards) cardColor(incoming.indexOf(k).coerceAtLeast(0)) else Color.Unspecified
                val tint = if (cards && cardTint != null) cardTint(item, base) else base
                Column(
                    Modifier
                        .zIndex(if (lifted) 1f else 0f)
                        .onSizeChanged { drag.heights[k] = it.height }
                        .then(if (cards && i > 0) Modifier.padding(top = 10.dp) else Modifier)
                        .graphicsLayer {
                            translationY = if (lifted) drag.offset else 0f
                            shadowElevation = if (lifted && !cards) 8.dp.toPx() else 0f
                        },
                ) {
                    if (!cards && i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = c.outlineVariant)
                    val body = @Composable {
                        if (cards) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .background(tint)
                                    .then(if (onClick != null) Modifier.clickable { onClick(item) } else Modifier)
                                    .then(
                                        if (items.size > 1) Modifier.pointerInput(k) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { start(k) },
                                                onDrag = { change, amount -> change.consume(); move(k, amount.y) },
                                                onDragEnd = { finish() },
                                                onDragCancel = { finish() },
                                            )
                                        } else Modifier,
                                    )
                                    .padding(cardPadding),
                            ) { row(item) }
                        } else {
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
                                                    onDragStart = { start(k) },
                                                    onDrag = { change, amount -> change.consume(); move(k, amount.y) },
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
                    }
                    val swipe = @Composable {
                        if (onDelete != null) {
                            SwipeToDelete(k, onDelete = { if (confirm != null) asking = item else onDelete(item) }, color = tint, open = swipeOpen) { body() }
                        } else {
                            body()
                        }
                    }
                    if (cards) {
                        // The card is clipped to its corners; a decoration (Lịch âm's cat) sits on its top edge, outside the clip.
                        Box {
                            Box(Modifier.padding(top = overhang).shadow(if (lifted) 8.dp else 0.dp, cardShape).clip(cardShape)) { swipe() }
                            if (decoration != null) Box(Modifier.align(Alignment.TopStart).padding(start = 16.dp)) { decoration(item, incoming.indexOf(k)) }
                        }
                    } else {
                        swipe()
                    }
                }
            }
}
        }
    }
    asking?.let { item ->
        val (title, text) = confirm!!(item)
        ConfirmSheet(title = title, text = text, confirm = "Remove", onConfirm = { onDelete?.invoke(item) }, onClose = { asking = null })
    }
}

/**
 * The suite's dashed add card: a dashed outline and a + with [label], at the end of a list of cards.
 */
@Composable
fun AddCard(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .dashedBorder(c.outline, shape)
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, tint = c.onSurface, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = c.onSurface)
    }
}

/** A 1 dp dashed outline in [shape], like the draft's add pills and cards. */
fun Modifier.dashedBorder(color: Color, shape: androidx.compose.ui.graphics.Shape): Modifier = drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    drawOutline(
        outline,
        color,
        style = androidx.compose.ui.graphics.drawscope.Stroke(
            width = 1.dp.toPx(),
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        ),
    )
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
                Text(title, style = MaterialTheme.typography.headlineSmall)
                if (subtitle != null) Hint(subtitle, Modifier.padding(top = 4.dp))
            }
            // The sheet lands first; its rows fade in just after.
            val rows = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(Unit) { rows.animateTo(1f, tween(220, delayMillis = 140)) }
            Column(
                Modifier.fillMaxWidth().graphicsLayer { alpha = rows.value; translationY = (1f - rows.value) * 8.dp.toPx() },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { content(close) }
        }
    }
    val color = MaterialTheme.colorScheme.surfaceContainerLowest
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
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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

/**
 * Slides a row to its new place when the list above it changes, such as a bus moving to the top after
 * you heart it. Use it inside key(...) so each row keeps its own place.
 */
fun Modifier.animatePlacement(): Modifier = composed {
    val scope = rememberCoroutineScope()
    val holder = remember { PlacementHolder() }
    val shift = remember { androidx.compose.animation.core.Animatable(0f) }
    this
        .onPlaced { c ->
            val y = c.positionInParent().y
            val old = holder.y
            holder.y = y
            if (old != null && old != y) {
                scope.launch {
                    shift.snapTo(shift.value + (old - y))
                    shift.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 380f))
                }
            }
        }
        .graphicsLayer { translationY = shift.value }
}

private class PlacementHolder {
    var y: Float? = null
}

/**
 * Turns 0 to 1 and back once each time [value] changes after the first look, for a soft flash.
 */
@Composable
fun rememberFlash(value: Any?): Float {
    val p = remember { androidx.compose.animation.core.Animatable(0f) }
    var last by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value != last) {
            last = value
            p.snapTo(1f)
            p.animateTo(0f, tween(700))
        }
    }
    return p.value
}
