package com.thangkieu.purrlook.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.R
import kotlin.math.abs
import kotlin.math.roundToInt

private val tabs = listOf("Stocks", "Photos", "Transport", "Lịch âm")
private val tabIcons = listOf(R.drawable.ic_tab_stocks, R.drawable.ic_tab_photos, R.drawable.ic_tab_transit, R.drawable.ic_tab_lunar)

/** The open tab is this much wider than the others, to fit its name. */
private const val EXTRA = 0.7f

private val Glide = spring<Float>(dampingRatio = 0.8f, stiffness = 400f)

/**
 * The Purr suite's floating pill bar: a white pill with the open tab filled in ink,
 * showing its icon and name; the other tabs show just their icon.
 *
 * One number, the pill's place counted in tabs, drives the pill and the width of every tab, so they move
 * together. It is read only while laying out and drawing, so a frame of the glide composes nothing.
 */
@Composable
internal fun PillBar(tab: Int, onTab: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val place = remember { Animatable(tab.toFloat()) }
    LaunchedEffect(tab) { place.animateTo(tab.toFloat(), Glide) }

    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)) {
        Surface(shape = RoundedCornerShape(32.dp), color = c.surfaceContainerLowest, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.padding(6.dp).height(52.dp)) {
                Layout(content = {
                    Box(Modifier.testTag("tab-pill").background(c.onSurface, RoundedCornerShape(26.dp)))
                }) { pill, constraints ->
                    val unit = constraints.maxWidth / (tabs.size + EXTRA)
                    val box = pill.first().measure(Constraints.fixed((unit * (1 + EXTRA)).roundToInt(), constraints.maxHeight))
                    layout(constraints.maxWidth, constraints.maxHeight) { box.place((unit * place.value).roundToInt(), 0) }
                }
                Layout(
                    modifier = Modifier
                        .selectableGroup()
                        // Icons and names turn light exactly where the pill is under them, so they stay
                        // readable all the way through the glide.
                        .drawWithCache {
                            val light = Paint().apply { colorFilter = ColorFilter.tint(c.surface, BlendMode.SrcIn) }
                            val unit = size.width / (tabs.size + EXTRA)
                            val corner = CornerRadius(26.dp.toPx())
                            val path = Path()
                            onDrawWithContent {
                                drawContent()
                                val left = unit * place.value
                                path.rewind()
                                path.addRoundRect(RoundRect(Rect(left, 0f, left + unit * (1 + EXTRA), size.height), corner))
                                clipPath(path) {
                                    drawIntoCanvas { canvas ->
                                        canvas.withSaveLayer(Rect(0f, 0f, size.width, size.height), light) { this@onDrawWithContent.drawContent() }
                                    }
                                }
                            }
                        },
                    content = { tabs.forEachIndexed { i, label -> TabItem(i, label, on = tab == i, onClick = { onTab(i) }) } },
                ) { items, constraints ->
                    val unit = constraints.maxWidth / (tabs.size + EXTRA)
                    // The spring can run a little past the first or last tab; the tabs themselves stay put.
                    val at = place.value.coerceIn(0f, tabs.size - 1f)
                    var x = 0f
                    val lefts = IntArray(items.size)
                    val placed = items.mapIndexed { i, item ->
                        val w = unit * (1 + EXTRA * (1 - abs(at - i)).coerceAtLeast(0f))
                        lefts[i] = x.roundToInt()
                        x += w
                        item.measure(Constraints.fixed(x.roundToInt() - lefts[i], constraints.maxHeight))
                    }
                    layout(constraints.maxWidth, constraints.maxHeight) { placed.forEachIndexed { i, p -> p.place(lefts[i], 0) } }
                }
            }
        }
    }
}

/** One tab: its icon, and its name while it is open. The name fades and makes room as the tab opens. */
@Composable
private fun TabItem(i: Int, label: String, on: Boolean, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val name = animateFloatAsState(if (on) 1f else 0f, Glide, label = "tabName")
    Row(
        Modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(26.dp))
            .selectable(selected = on, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(tabIcons[i]), contentDescription = null, tint = ink)
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = ink,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clearAndSetSemantics {}
                .layout { text, constraints ->
                    // Measured at full width every time, so the text isn't laid out again on each frame.
                    val p = text.measure(Constraints(maxHeight = constraints.maxHeight))
                    val w = (p.width * name.value.coerceIn(0f, 1f)).roundToInt().coerceAtMost(constraints.maxWidth)
                    layout(w, p.height) { p.place(0, 0) }
                }
                .graphicsLayer { alpha = name.value.coerceIn(0f, 1f) }
                .padding(start = 8.dp),
        )
    }
}
