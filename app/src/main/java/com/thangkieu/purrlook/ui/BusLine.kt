package com.thangkieu.purrlook.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.BusService
import com.thangkieu.purrlook.core.Format
import kotlinx.coroutines.delay

/** How often an arriving bus's row switches its light red band on and off. */
const val BLINK_MS = 600L

/** Amber of a starred bus. */
val FavAmber = Color(0xFFD99400)

/** True while a blinking row shows its light red band. Every row uses the clock, so all of them blink together. */
@Composable
fun blinkLit(on: Boolean): Boolean {
    var lit by remember { mutableStateOf(true) }
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        while (true) {
            val t = System.currentTimeMillis()
            lit = (t / BLINK_MS) % 2 == 0L
            delay(BLINK_MS - t % BLINK_MS)
        }
    }
    return on && lit
}

@Composable
private fun isDarkSurface() = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** The light green of the bus icon. */
@Composable
fun busIconGreen(): Color = if (isDarkSurface()) Color(0xFF81C784) else Color(0xFF4CAF50)

/** The light red band of an arriving bus's row: the same colours as on the bus widget. */
@Composable
fun arrRed(): Color = if (isDarkSurface()) Color(0xFF5C2B27) else Color(0xFFFDE0DC)

/**
 * One bus in a list: ☆/★, the bus, its number, then up to three times, each in its own column on the right.
 * Tap the row to give it a light background, so its times are easy to follow across a long list.
 * While a bus is arriving ("Arr") the whole row blinks light red.
 */
@Composable
fun BusLine(
    bus: BusService,
    now: Long,
    fav: Boolean,
    onFav: () -> Unit,
    marked: Boolean,
    onTap: () -> Unit,
    timeWidth: Dp,
    numberStyle: TextStyle,
    timeStyle: TextStyle,
    laterColor: Color,
    modifier: Modifier = Modifier,
) {
    val doubleDeck = bus.nextType(now) == "DD"
    val times = bus.arrivals.filter { it > now - 60_000 }.take(3)
    val anyArr = times.any { ((it - now) / 60_000.0).toInt() <= 0 }
    val lit = blinkLit(anyArr)
    val markColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
    val band by animateColorAsState(
        when {
            lit -> arrRed()
            marked -> markColor
            else -> markColor.copy(alpha = 0f)
        },
        animationSpec = tween(150),
        label = "arr band",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(band)
            .clickable(onClickLabel = if (marked) "Remove highlight" else "Highlight", onClick = onTap)
            .heightIn(min = 36.dp)
            .padding(end = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(role = Role.Button, onClickLabel = if (fav) "Remove ${bus.no} from favourites" else "Add ${bus.no} to favourites", onClick = onFav),
        ) {
            Text(
                if (fav) "★" else "☆",
                fontSize = 18.sp,
                color = if (fav) FavAmber else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        }
        Icon(
            painterResource(if (doubleDeck) R.drawable.ic_bus_dd else R.drawable.ic_bus),
            contentDescription = if (doubleDeck) "Double decker" else null,
            tint = busIconGreen(),
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(bus.no, style = numberStyle, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
        repeat(3) { k ->
            val t = times.getOrNull(k)
            val text = when {
                t != null -> Format.minutesUntil(t, now)
                k == 0 -> "–"
                else -> ""
            }
            val base = if (k == 0) MaterialTheme.colorScheme.onSurface else laterColor
            Text(
                text,
                modifier = Modifier.width(timeWidth),
                textAlign = TextAlign.End,
                fontWeight = if (k == 0 || text == "Arr") FontWeight.SemiBold else FontWeight.Normal,
                color = base,
                maxLines = 1,
                style = timeStyle.copy(fontFeatureSettings = "tnum"),
            )
        }
    }
}
