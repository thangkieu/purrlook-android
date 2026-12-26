package com.thangkieu.purrlook.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thangkieu.purrlook.R
import kotlin.math.roundToInt

/** Blur needs Android 12 or newer. */
val canBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Your own cover, the way Purrdo has it: the picture fills the whole top, under the status bar, with the title and
 * buttons on it. This says how far it has folded. It follows the open tab: each tab starts with an empty space as
 * tall as the picture, so scrolling through that folds it to a slim bar, where it stays. Sizes are in pixels.
 */
@Stable
class CoverHeader {
    /** The picture at full height and as a slim bar. */
    var tall by mutableFloatStateOf(0f)
    var bar by mutableFloatStateOf(0f)
    /** The open tab also shows something of its own on the picture, so it is taller there. */
    var extra by mutableStateOf(false)
    /** A page without a cover, such as an album, lies over it. */
    var hidden by mutableStateOf(false)
    private var scroll by mutableStateOf<ScrollState?>(null)
    private var held by mutableFloatStateOf(0f)

    /** From 0 (full picture) to 1 (slim bar). */
    val folded: Float by derivedStateOf {
        maxOf(((scroll?.value ?: 0) / (tall - bar).coerceAtLeast(1f)).coerceIn(0f, 1f), held)
    }

    /** Where the picture ends now. */
    val bottom: Float get() = tall - folded * (tall - bar)

    /** Follows another tab. A folded header stays folded until [release], so it opens smoothly instead of jumping. */
    fun follow(other: ScrollState) {
        if (scroll === other) return
        if (scroll != null) held = folded
        scroll = other
    }

    suspend fun release() = animate(held, 0f, animationSpec = tween(360)) { v, _ -> held = v }
}

/**
 * What every tab needs to know about the cover. [own] is false while the painted one shows. [name] is what screen
 * readers call your picture. [onTap] is null when a tap does nothing, and [next] when there is no other cover.
 */
class CoverShow(
    val header: CoverHeader,
    val own: Boolean,
    val open: () -> Unit,
    val onTap: (() -> Unit)?,
    val next: (() -> Unit)? = null,
    val tapName: String = "",
    val name: String = "",
)

val LocalCover = compositionLocalOf { CoverShow(CoverHeader(), own = false, open = {}, onTap = null) }

/** False for the tab that is on its way out. */
val LocalTabActive = compositionLocalOf { true }

/** True for buttons that lie on your picture, which are see-through and white in both themes. */
val LocalOnPhoto = compositionLocalOf { false }

@Composable
fun rememberCoverHeader(): CoverHeader {
    val header = remember { CoverHeader() }
    val bar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + slimBarHeight()
    val tall by animateDpAsState(maxOf(coverTall(header.extra), bar + if (header.extra) 150.dp else 64.dp), tween(360), label = "coverHeight")
    with(LocalDensity.current) {
        header.tall = tall.toPx()
        header.bar = bar.toPx()
    }
    return header
}

/** The picture's height, the same shares of the screen as in Purrdo. */
@Composable
internal fun coverTall(extra: Boolean = false): Dp = LocalConfiguration.current.screenHeightDp.coerceIn(500, 900).dp * (if (extra) 0.36f else 0.29f)

private const val TITLE = 44
private const val SLIM = 0.56f

/** The slim bar's height without the status bar. Grows with the phone's text size. */
@Composable
internal fun slimBarHeight(): Dp = with(LocalDensity.current) { TITLE.sp.toDp() * SLIM * 1.1f + 20.sp.toDp() } + 18.dp

/** Ties the header to the open tab's page. */
@Composable
fun FollowCover(header: CoverHeader, scroll: ScrollState, hidden: Boolean, extra: Boolean) {
    DisposableEffect(header, scroll, hidden, extra) {
        header.hidden = hidden
        if (!hidden) {
            header.extra = extra
            header.follow(scroll)
        }
        onDispose {}
    }
    LaunchedEffect(header, scroll) { header.release() }
}

/** The page behind the cards: the app's own ground with the picture's light on it, far softer than the picture itself. */
@Composable
fun CoverGround(look: CoverLook) {
    val strength = if (LocalDark.current) 0.42f else 0.3f
    AnimatedContent(look, transitionSpec = { coverFade() }, contentKey = { it.ref.id }, label = "ground") { l ->
        Canvas(Modifier.fillMaxSize()) {
            drawImage(l.blurred, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = strength, filterQuality = FilterQuality.High)
        }
    }
}

/** The new picture fades in over the old one, which stays put until it is covered, so nothing flashes in between. */
private fun coverFade() = ContentTransform(fadeIn(tween(FADE)), fadeOut(tween(1, delayMillis = FADE)), targetContentZIndex = coverLayer++)

/** The new picture slides in from the right over the old one, which moves away more slowly underneath. */
private fun coverSlide() = ContentTransform(
    slideInHorizontally(tween(SLIDE, easing = FastOutSlowInEasing)) { it },
    // It stays a little longer than the slide, so quick taps never show a gap.
    slideOutHorizontally(tween(SLIDE, easing = FastOutSlowInEasing)) { -it / 3 } + fadeOut(tween(1, delayMillis = SLIDE + 150)),
    targetContentZIndex = coverLayer++,
)

private const val FADE = 700
private const val SLIDE = 450

/** Each new picture goes above the ones before it, also when an earlier one comes back mid-fade. */
private var coverLayer = 1f

/**
 * The picture itself, on one layer under all the tabs, so a video plays on when you change tab. The video stops while
 * something is over it ([resting]) and while only the slim bar is left of it.
 */
@Composable
fun CoverPicture(header: CoverHeader, look: CoverLook, dim: Float, blur: Float, resting: Boolean, slide: () -> Boolean) {
    if (header.tall <= 0f) return
    val slim by remember(header) { derivedStateOf { header.folded > 0.95f } }
    val play = !resting && !header.hidden && !slim
    // Counts the changes, so a picture that comes back mid-slide arrives like a new one instead of from where it was.
    val last = remember { arrayOf(look.ref.id) }
    val turn = remember { intArrayOf(0) }
    if (last[0] != look.ref.id) { last[0] = look.ref.id; turn[0]++ }
    PictureWithShade(header.tall, { header.tall - header.bottom }, { header.folded }, look.shade, dim, shadeOf(MaterialTheme.colorScheme.primary)) {
        AnimatedContent(
            look to turn[0],
            transitionSpec = { if (slide()) coverSlide() else coverFade() },
            contentKey = { it.second },
            label = "cover",
        ) { (l, _) ->
            val soft = if (blur > 0.01f && canBlur) Modifier.blur((36f * blur).dp) else Modifier
            if (l.video != null) {
                val settled = transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
                val player = remember(l.video) { CoverPlayer(l.video) }
                val still by animateFloatAsState(if (player.showing) 0f else 1f, tween(300), label = "coverStill")
                Box(Modifier.fillMaxSize().then(soft)) {
                    CoverVideoLayer(player, l.ref, l.image.width, l.image.height, play && settled)
                    Canvas(Modifier.fillMaxSize()) { if (still > 0f) drawCover(l.image, l.ref, still) }
                }
            } else {
                Canvas(Modifier.fillMaxSize().then(soft)) { drawCover(l.image, l.ref) }
            }
        }
    }
}

/** A picture, [cut] pixels of it folded away, with the shade its words need. Also used where you place a cover. */
@Composable
fun PictureWithShade(tall: Float, cut: () -> Float, folded: () -> Float, need: Float, dim: Float, shade: Color, picture: @Composable () -> Unit) {
    val height = with(LocalDensity.current) { tall.toDp() }
    Box(Modifier.fillMaxWidth().height(height).graphicsLayer { translationY = -cut(); clip = true }) {
        // The picture moves at half the speed, so the slim bar shows its middle.
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = cut() / 2f }) { picture() }
        Canvas(Modifier.fillMaxSize()) {
            if (dim > 0f) drawRect(shade.copy(alpha = dim.coerceIn(0f, 0.85f)))
            // Under the status bar icons.
            val top = cut()
            drawRect(
                Brush.verticalGradient(listOf(shade.copy(alpha = 0.5f), shade.copy(alpha = 0f)), startY = top, endY = top + 96.dp.toPx()),
                topLeft = Offset(0f, top), size = Size(size.width, 96.dp.toPx()),
            )
            val f = folded()
            // Behind the title while tall, then over the whole bar.
            val from = size.height - (size.height * 0.72f).coerceAtMost(290.dp.toPx())
            drawRect(
                Brush.verticalGradient(
                    listOf(shade.copy(alpha = 0f), shade.copy(alpha = need)),
                    startY = from, endY = from + (size.height - from) * 0.45f,
                ),
                topLeft = Offset(0f, from), alpha = 1f - f,
            )
            drawRect(Brush.horizontalGradient(0.6f to shade.copy(alpha = need), 1f to shade.copy(alpha = need * 0.5f)), alpha = f)
        }
    }
}

/** A tab whose cards scroll under your picture, with [words] on it. */
@Composable
fun CoverPage(cover: CoverShow, scroll: ScrollState, content: @Composable ColumnScope.() -> Unit, words: @Composable () -> Unit) {
    val header = cover.header
    val tap by rememberUpdatedState(cover.onTap)
    val open by rememberUpdatedState(cover.open)
    val haptics = LocalHapticFeedback.current
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                // Caught here, not on the header, so dragging the picture still scrolls.
                .pointerInput(header) {
                    fun onPicture(at: Offset) = header.folded <= 0.4f && at.y < header.bottom
                    detectTapGestures(
                        onLongPress = {
                            if (onPicture(it)) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                open()
                            }
                        },
                    ) { if (onPicture(it)) tap?.invoke() }
                }
                // Cards disappear under the edge of the picture, so it never shows through them.
                .drawWithContent { clipRect(top = header.bottom) { this@drawWithContent.drawContent() } }
                .verticalScroll(scroll)
                .padding(bottom = 16.dp),
        ) {
            // The picture lies on another layer, so this space over it is what TalkBack finds.
            Spacer(Modifier.fillMaxWidth().height(with(LocalDensity.current) { header.tall.toDp() } + 14.dp).coverSemantics(cover))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        }
        words()
    }
}

/** The picture for screen readers: what it is, the same tap and long press, and the next cover as an action of its own. */
internal fun Modifier.coverSemantics(cover: CoverShow) = semantics {
    contentDescription = cover.name
    // Says which one it is now after moving on.
    liveRegion = LiveRegionMode.Polite
    cover.onTap?.let { tap -> onClick(cover.tapName) { tap(); true } }
    onLongClick("Open your covers") { cover.open(); true }
    cover.next?.let { next -> customActions = listOf(CustomAccessibilityAction("Next cover") { next(); true }) }
}

/** Everything on the picture: the title with its menu, the line under it, the buttons, and what the tab adds ([overlay]). */
@Composable
fun CoverWords(
    header: CoverHeader,
    title: String,
    line: String?,
    menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)?,
    overlay: (@Composable () -> Unit)?,
    buttons: @Composable RowScope.() -> Unit,
) {
    val density = LocalDensity.current
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else 0f
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val folded by remember(header) { derivedStateOf { header.folded > 0.4f } }
    var buttonsWide by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(with(density) { header.tall.toDp() })
            .graphicsLayer { translationY = header.bottom - header.tall }
            // The cards run on behind the slim bar; a tap on the bar must not reach one there.
            .then(if (folded) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier),
    ) {
        // In the slim bar the words share their line with the buttons, so they shrink enough to clear them.
        val room = with(density) { (LocalConfiguration.current.screenWidthDp - 22 - 20).dp.toPx() } - buttonsWide
        fun shrink(to: Float, width: Float) = 1f - (1f - minOf(to, room / width.coerceAtLeast(1f))) * header.folded
        Column(Modifier.align(Alignment.BottomStart).padding(start = 22.dp, end = 20.dp, bottom = 18.dp).graphicsLayer { translationY = header.folded * 6.dp.toPx() }) {
            if (overlay != null) Box(Modifier.padding(bottom = 8.dp).graphicsLayer { alpha = (1f - 2.4f * header.folded).coerceIn(0f, 1f) }) { overlay() }
            val size = when { title.length <= 10 -> TITLE; title.length <= 14 -> 38; else -> 32 }
            var open by remember { mutableStateOf(false) }
            Box(
                Modifier.graphicsLayer {
                    // Long names start smaller, so they shrink less.
                    val s = shrink(minOf(SLIM * TITLE / size, 0.7f), this.size.width)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(sign, 1f)
                },
            ) {
                Row(
                    if (menu == null) Modifier else Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = "$title options") { open = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = size.sp, lineHeight = (TITLE * 1.1f).sp, letterSpacing = (-0.02f * size).sp, fontWeight = FontWeight.ExtraBold),
                        color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                    )
                    if (menu != null) Icon(painterResource(R.drawable.ic_chevron_down), contentDescription = null, tint = Color.White, modifier = Modifier.padding(start = 2.dp).size(30.dp))
                }
                if (menu != null) DropdownMenu(expanded = open, onDismissRequest = { open = false }) { menu { open = false } }
            }
            if (line != null) Text(
                line, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 20.sp), color = Color.White.copy(alpha = 0.86f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    val s = shrink(1f, this.size.width)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(sign, 0.5f)
                },
            )
        }
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = statusBar + 8.dp, end = 12.dp)
                .onSizeChanged { buttonsWide = it.width.toFloat() }
                // Stays put while the picture folds away under it.
                .graphicsLayer { translationY = header.tall - header.bottom + header.folded * 4.dp.toPx() },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { CompositionLocalProvider(LocalOnPhoto provides true) { buttons() } }
    }
}

/** The colours of a round, see-through button on the picture. */
@Composable
fun photoButtonColors() = shadeOf(MaterialTheme.colorScheme.primary).copy(alpha = 0.5f).let { shade ->
    IconButtonDefaults.filledIconButtonColors(containerColor = shade, contentColor = Color.White, disabledContainerColor = shade, disabledContentColor = Color.White.copy(alpha = 0.7f))
}

@Composable
fun PhotoButton(icon: Painter, label: String, onClick: () -> Unit) {
    FilledIconButton(onClick = onClick, modifier = Modifier.size(44.dp), colors = photoButtonColors()) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
    }
}
