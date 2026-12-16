package com.thangkieu.purrlook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

/** A big title like Purrdo's list names, with a short line under it and buttons on the right. */
@Composable
fun ScreenTitle(text: String, subtitle: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    val openSettings = LocalOpenSettings.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 28.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        trailing()
        IconButton(onClick = openSettings) {
            Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A rounded card on the tinted background, like Purrdo's task rows. */
@Composable
fun Section(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            content()
        }
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/** A rounded chip that fills teal when picked, Purrdo's filter chip look. */
@Composable
fun Pill(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Row(Modifier.padding(horizontal = 2.dp, vertical = 6.dp)) { label() } },
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = Color.Transparent,
        ),
    )
}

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

/** A small label above a group of rows, in caps like Purrdo's group headings. */
@Composable
fun Overline(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp, fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
}
