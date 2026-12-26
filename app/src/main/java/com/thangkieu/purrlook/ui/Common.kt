package com.thangkieu.purrlook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material.icons.filled.Check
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
    contentPadding: androidx.compose.ui.unit.Dp = 16.dp,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    content: @Composable ColumnScope.() -> Unit,
) {
    // The suite's card: 22 dp corners, its title inside at the top in Nunito.
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = color),
    ) {
        Column(Modifier.padding(contentPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 28.dp).padding(start = if (contentPadding == 0.dp) 16.dp else 0.dp, end = if (contentPadding == 0.dp) 8.dp else 0.dp, top = if (contentPadding == 0.dp) 12.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    action?.invoke()
                }
            }
            content()
        }
    }
}

/** A round ink + button, as in the Purr suite's drafts. */
@Composable
fun AddButton(description: String, onClick: () -> Unit) {
    androidx.compose.material3.FilledIconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp),
        colors = if (LocalOnPhoto.current) photoButtonColors() else androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.onSurface,
            contentColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Icon(Icons.Filled.Add, contentDescription = description)
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/**
 * The Purr suite's pill: white with a thin line, filled with ink when picked. [small] keeps bus numbers
 * and lines compact, and shows a tick when picked since those pick several at once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Pill(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier, small: Boolean = false) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier.heightIn(min = if (small) 32.dp else 38.dp),
        leadingIcon = if (selected && small) ({ Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }) else null,
        shape = androidx.compose.foundation.shape.CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            selectedContainerColor = MaterialTheme.colorScheme.onSurface,
            selectedLabelColor = MaterialTheme.colorScheme.surface,
            selectedLeadingIconColor = MaterialTheme.colorScheme.surface,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

/** The suite's dashed round + at the end of a row of pills, like New list. */
@Composable
fun AddPill(description: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(38.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .dashedBorder(c.outline, androidx.compose.foundation.shape.CircleShape)
            .clickable(onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, tint = c.onSurface, modifier = Modifier.size(18.dp))
    }
}

/** A ⋮ button for renaming or deleting the selected album or place, so the chips row stays clean. */
@Composable
fun ChipMenu(what: String, onRename: () -> Unit, onDelete: (() -> Unit)?, onReorder: (() -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "$what options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Rename $what") }, onClick = { open = false; onRename() })
            if (onReorder != null) {
                DropdownMenuItem(text = { Text("Reorder ${what}s") }, onClick = { open = false; onReorder() })
            }
            if (onDelete != null) {
                DropdownMenuItem(text = { Text("Delete $what", color = MaterialTheme.colorScheme.error) }, onClick = { open = false; onDelete() })
            }
        }
    }
}

/** The suite's fields are soft grey pills with no line until you type in them. */
val FieldShape = RoundedCornerShape(26.dp)

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
)

/** A thin line between rows in a card. */
@Composable
fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

/** Today's price line, the same drawing as the widget's chart. Nothing shows with fewer than two prices. */
@Composable
fun PriceChart(points: List<Double>, previousClose: Double?, modifier: Modifier = Modifier, thin: Boolean = false) {
    if (points.size < 2) return
    val baseColor = MaterialTheme.colorScheme.outline
    val upColor = changeColor(1)
    val downColor = changeColor(-1)
    Canvas(modifier) {
        val pad = if (thin) 2.dp.toPx() else 4.dp.toPx()
        val plot = Chart.plot(points, previousClose, size.width, size.height, pad) ?: return@Canvas
        val color = when (plot.direction) {
            1 -> upColor
            -1 -> downColor
            else -> Color(ChartBitmap.FLAT)
        }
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
