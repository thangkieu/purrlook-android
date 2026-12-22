package com.thangkieu.purrlook.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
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
import kotlin.math.PI
import kotlin.math.cos

/** One full breath of an arriving bus's band: faint, full, faint again. */
const val PULSE_MS = 2400L

/** How much of the band stays at its faintest. */
const val PULSE_FLOOR = 0.3f

/** Rose pink of a favourite's heart, so it doesn't read as the red of "Arr". */
@Composable
fun favPink(): Color = if (isDarkSurface()) Color(0xFFFF7FA8) else Color(0xFFC0466E)

/** The red of an arriving bus's number and its "Arr": the same as on the bus widget. */
@Composable
fun arrText(): Color = if (isDarkSurface()) Color(0xFFFF9F7F) else Color(0xFFA9432A)

/**
 * How strong an arriving row's band is right now, from [PULSE_FLOOR] to 1, easing in and out. Every row
 * goes by the clock, so they all breathe together.
 */
@Composable
fun arrPulse(on: Boolean): Float {
    var p by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        while (true) {
            withFrameMillis { }
            val phase = (System.currentTimeMillis() % PULSE_MS).toFloat() / PULSE_MS
            p = PULSE_FLOOR + (1f - PULSE_FLOOR) * (0.5f - 0.5f * cos(2 * PI.toFloat() * phase))
        }
    }
    return if (on) p else 0f
}

@Composable
private fun isDarkSurface() = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** The light green of the bus icon. */
@Composable
fun busIconGreen(): Color = if (isDarkSurface()) Color(0xFF81C784) else Color(0xFF4CAF50)

/** The light red band of an arriving bus's row: the same colours as on the bus widget. */
@Composable
fun arrRed(): Color = if (isDarkSurface()) Color(0xFF3F2C24) else Color(0xFFF8D3C0)

/**
 * One bus in a list: a heart to make it a favourite, the bus, its number, then up to three times, each in its own column on the right.
 * Tap the row to give it a light background, so its times are easy to follow across a long list.
 * While a bus is arriving its number and "Arr" turn red, only "Arr" is bold, and the row's light red band
 * fades gently in and out. No other time is bold.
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
    val pulse = arrPulse(anyArr)
    val markColor = MaterialTheme.colorScheme.surfaceContainerLow
    val markBand by animateColorAsState(
        if (marked) markColor else markColor.copy(alpha = 0f),
        animationSpec = tween(150),
        label = "mark band",
    )
    val band = if (anyArr) arrRed().copy(alpha = pulse) else markBand
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(band)
            .clickable(onClickLabel = if (marked) "Remove highlight" else "Highlight", onClick = onTap)
            .heightIn(min = 44.dp)
            .padding(start = 4.dp, end = 10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(role = Role.Button, onClickLabel = if (fav) "Remove ${bus.no} from favourites" else "Add ${bus.no} to favourites", onClick = onFav),
        ) {
            // The heart pops when you make the bus a favourite, as drafted.
            val pop = remember { androidx.compose.animation.core.Animatable(1f) }
            var was by remember { mutableStateOf(fav) }
            LaunchedEffect(fav) {
                if (fav && !was) {
                    pop.snapTo(1f)
                    pop.animateTo(1.35f, tween(110))
                    pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 600f))
                }
                was = fav
            }
            Icon(
                painterResource(if (fav) R.drawable.ic_heart else R.drawable.ic_heart_outline),
                contentDescription = null,
                tint = if (fav) favPink() else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            )
        }
        Icon(
            painterResource(if (doubleDeck) R.drawable.ic_bus_dd else R.drawable.ic_bus),
            contentDescription = if (doubleDeck) "Double decker" else null,
            tint = busIconGreen(),
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            bus.no,
            style = numberStyle,
            fontWeight = FontWeight.ExtraBold,
            color = if (anyArr) arrText() else Color.Unspecified,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        repeat(3) { k ->
            val t = times.getOrNull(k)
            val text = when {
                t != null -> Format.minutesUntil(t, now)
                k == 0 -> "–"
                else -> ""
            }
            val isArr = text == "Arr"
            val base = when {
                isArr -> arrText()
                k == 0 -> MaterialTheme.colorScheme.onSurface
                else -> laterColor
            }
            Text(
                text,
                modifier = Modifier.width(timeWidth),
                textAlign = TextAlign.End,
                fontWeight = if (isArr) FontWeight.Bold else FontWeight.Normal,
                color = base,
                maxLines = 1,
                style = timeStyle.copy(fontFeatureSettings = "tnum"),
            )
        }
    }
}
