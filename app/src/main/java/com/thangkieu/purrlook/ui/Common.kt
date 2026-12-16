package com.thangkieu.purrlook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.draw.clip
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thangkieu.purrlook.core.Chart
import com.thangkieu.purrlook.widgets.ChartBitmap

/** Opens the settings sheet; the app shell provides it so every screen's title can show the gear. */
val LocalOpenSettings = compositionLocalOf<() -> Unit> { {} }

/** The screen's name in Space Grotesk, with a short line under it and buttons on the right, as on the design page. */
@Composable
fun ScreenTitle(text: String, subtitle: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    val openSettings = LocalOpenSettings.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 24.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        trailing()
        IconButton(onClick = openSettings) {
            Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A heading above a white card with 16dp corners, the design page's grouping. */
@Composable
fun Section(
    title: String? = null,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                action?.invoke()
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

/** A small round + button for a section's title row. */
@Composable
fun AddButton(description: String, onClick: () -> Unit) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Surface(
            onClick = onClick,
            modifier = Modifier.size(32.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Add, contentDescription = description, modifier = Modifier.size(18.dp)) }
        }
    }
}

/**
 * A row you swipe from right to left to delete, with a red bin showing underneath as it moves.
 * Give each row its own [key], so a deleted row's swipe doesn't carry over to the next one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToDelete(key: Any, onDelete: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.runtime.key(key) {
        val state = rememberSwipeToDismissBoxState(
            confirmValueChange = { value ->
                if (value == SwipeToDismissBoxValue.EndToStart) {
                    onDelete()
                    true
                } else {
                    false
                }
            },
        )
        SwipeToDismissBox(
            state = state,
            enableDismissFromStartToEnd = false,
            backgroundContent = {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.error).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onError)
                }
            },
        ) {
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLowest)) { content() }
        }
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/**
 * The design page's chip: 40dp tall and fully round, teal with white bold text when picked,
 * white with a grey edge when not. [small] is the squarer 10dp chip used for bus numbers and lines.
 */
@Composable
fun Pill(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier, small: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (small) 10.dp else 20.dp)
    // Material pads every tappable surface out to 48dp. That left wide gaps between the small chips and
    // put the chips out of line with the round + and the ⋮ beside them, so chips keep their own size.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected }.heightIn(min = if (small) 34.dp else 40.dp),
        shape = shape,
        color = if (selected) c.primary else c.surfaceContainerLowest,
        contentColor = if (selected) c.onPrimary else c.onSurface,
        border = if (selected) null else BorderStroke(1.dp, c.outline),
    ) {
        Box(Modifier.padding(horizontal = if (small) 10.dp else 16.dp), contentAlignment = Alignment.Center) {
            ProvideTextStyle(
                (if (small) MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp) else MaterialTheme.typography.bodyMedium)
                    .copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            ) { Box(Modifier.heightIn(min = if (small) 34.dp else 40.dp), contentAlignment = Alignment.Center) { label() } }
        }
    }
    }
}

/** The round "+" button at the end of a row of chips, as on the design page. */
@Composable
fun AddPill(description: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.size(40.dp),
        shape = CircleShape,
        color = c.surfaceContainerLowest,
        contentColor = c.onSurface,
        border = BorderStroke(1.dp, c.outline),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Add, contentDescription = description, modifier = Modifier.size(18.dp)) }
    }
}

/** A ⋮ button for renaming or deleting the selected album or place, so the chips row stays clean. */
@Composable
fun ChipMenu(what: String, onRename: () -> Unit, onDelete: (() -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Filled.MoreVert, contentDescription = "$what options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Rename $what") }, onClick = { open = false; onRename() })
            if (onDelete != null) {
                DropdownMenuItem(text = { Text("Delete $what", color = MaterialTheme.colorScheme.error) }, onClick = { open = false; onDelete() })
            }
        }
    }
}

/** Text boxes as on the design page: white, 14dp corners, a grey edge that turns teal while typing. */
val FieldShape = RoundedCornerShape(14.dp)

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
)

/** A thin line between rows in a card. */
@Composable
fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

/** Today's price line, the same drawing as the widget's chart. Nothing shows with fewer than two prices. */
@Composable
fun PriceChart(points: List<Double>, previousClose: Double?, modifier: Modifier = Modifier, thin: Boolean = false) {
    if (points.size < 2) return
    val baseColor = MaterialTheme.colorScheme.outline
    Canvas(modifier) {
        val pad = if (thin) 2.dp.toPx() else 4.dp.toPx()
        val plot = Chart.plot(points, previousClose, size.width, size.height, pad) ?: return@Canvas
        val color = Color(
            when (plot.direction) {
                1 -> ChartBitmap.UP
                -1 -> ChartBitmap.DOWN
                else -> ChartBitmap.FLAT
            },
        )
        val line = Path().apply {
            plot.xs.indices.forEach { i -> if (i == 0) moveTo(plot.xs[i], plot.ys[i]) else lineTo(plot.xs[i], plot.ys[i]) }
        }
        if (!thin) {
            val fill = Path().apply {
                addPath(line)
                lineTo(plot.xs.last(), size.height)
                lineTo(plot.xs.first(), size.height)
                close()
            }
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.25f), color.copy(alpha = 0f))))
        }
        plot.baseY?.let { y ->
            drawLine(
                baseColor.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
            )
        }
        drawPath(line, color, style = Stroke(width = (if (thin) 1.5f else 2f) * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (!thin) drawCircle(color, radius = 3.dp.toPx(), center = Offset(plot.xs.last(), plot.ys.last()))
    }
}

/** A small grey label in caps, like "BUSES · LIVE" on the design page. */
@Composable
fun Overline(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, letterSpacing = 0.4.sp, fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** A short orange note on a pale orange ground, as the design page marks what isn't live. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}
