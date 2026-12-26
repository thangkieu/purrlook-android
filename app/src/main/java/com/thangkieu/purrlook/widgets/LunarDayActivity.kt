package com.thangkieu.purrlook.widgets

import com.thangkieu.purrlook.ui.ScrollSheet
import com.thangkieu.purrlook.ui.sheetScroll
import android.os.Bundle
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.thangkieu.purrlook.data.PhoneCalendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Lunar
import com.thangkieu.purrlook.core.LunarEvent
import com.thangkieu.purrlook.core.LunarMark
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.ui.PurrlookTheme
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId

/**
 * Opens from a tap on a date in the Lịch âm widget: a bottom sheet with that day's lunar date and
 * its festival and the lunar events you added, if any, and the next few days to keep. ‹ and › step a day at a time.
 */
class LunarDayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        skipTransition(opening = true)
        skipTransition(opening = false)
        super.onCreate(savedInstanceState)
        seeThroughBars()
        val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        val first = intent.getLongExtra(EXTRA_DAY, today)
        val state = runCatching { runBlocking { Store.get(this@LunarDayActivity) } }.getOrDefault(AppState())
        val mode = state.themeMode
        val phone = state.phoneEvents && PhoneCalendar.allowed(this)
        setContent {
            val dark = mode.isDark(isSystemInDarkTheme())
            PurrlookTheme(dark) {
                DaySheet(first, today, dark, phone, state.hiddenCalendars, state.lunarEvents, onClose = { finish() })
            }
        }
    }

    override fun finish() {
        super.finish()
        if (android.os.Build.VERSION.SDK_INT < 34) skipTransition(opening = false)
    }

    companion object {
        /** The same name as the widget's tap parameter, which Glance passes on as an extra. */
        const val EXTRA_DAY = "day"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySheet(first: Long, today: Long, dark: Boolean, phone: Boolean, hidden: List<Long>, own: List<LunarEvent>, onClose: () -> Unit) {
    var day by remember { mutableLongStateOf(first) }
    val context = LocalContext.current
    // That day's events from the phone's calendars, read off the main thread.
    val events by produceState<List<PhoneCalendar.Event>?>(initialValue = null, day, phone) {
        value = if (!phone) emptyList() else withContext(Dispatchers.IO) { PhoneCalendar.events(context, day, day, hidden) }
    }
    val red = if (dark) Color(0xFFFF6B5E) else Color(0xFFD7261E)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ScrollSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        val date = LocalDate.ofEpochDay(day)
        val lunar = PhoneLunar.lunarOf(day)
        val marks = remember(day) { Lunar.marksOn(PhoneLunar, day, own) }
        val next = remember(day) { Lunar.upcoming(PhoneLunar, day + 1, 60, own).take(3) }
        Column(
            Modifier.fillMaxWidth().sheetScroll(rememberScrollState()).padding(start = 24.dp, end = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Lunar.weekdayLong(date.dayOfWeek) + ", " + Lunar.dayMonthYear(date),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (day != today) TextButton(onClick = { day = today }) { Text("Hôm nay") }
                IconButton(onClick = { day -= 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Ngày trước") }
                IconButton(onClick = { day += 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Ngày sau") }
            }
            Column(Modifier.padding(end = 12.dp)) {
                Text(
                    lunar?.let { Lunar.dayName(it.day) + " " + Lunar.monthName(it) } ?: "Ngoài phạm vi",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = red,
                )
                val year = lunar?.let { "năm " + Lunar.yearName(it.year) }
                Text(
                    listOfNotNull(year, Lunar.countdown(day - today)).joinToString(" · "),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (own.isEmpty()) "Ngày lễ" else "Ngày lễ và sự kiện", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    marks.forEach { mark ->
                        Text(
                            mark.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = if (mark.major) red else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (marks.isEmpty()) {
                        Text(if (own.isEmpty()) "Ngày này không có ngày lễ" else "Ngày này không có ngày lễ hay sự kiện", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            if (phone) {
                Text("Lịch điện thoại", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
                ) {
                    val list = events
                    when {
                        list == null -> Text("Đang tải…", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                        list.isEmpty() -> Text("Không có sự kiện", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                        else -> Column {
                            list.forEachIndexed { i, e ->
                                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                                EventRow(e, day) {
                                    runCatching { context.startActivity(PhoneCalendar.openIntent(e).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                            }
                        }
                    }
                }
            }
            if (next.isNotEmpty()) {
                Text("Sắp tới", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
                ) {
                    Column {
                        next.forEachIndexed { i, m ->
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            NextRow(m, today, red) { day = m.epochDay }
                        }
                    }
                }
            }
        }
    }
}

/** One phone event: its calendar's colour, the time (or "Cả ngày"), the title and the calendar's name. A tap opens it in the calendar app. */
@Composable
private fun EventRow(e: PhoneCalendar.Event, day: Long, onClick: () -> Unit) {
    val context = LocalContext.current
    val time = remember(e, day) {
        val fmt = android.text.format.DateFormat.getTimeFormat(context)
        when {
            e.allDay || (e.firstDay < day && e.lastDay > day) -> "Cả ngày"
            e.firstDay < day -> "đến " + fmt.format(java.util.Date(e.end))
            e.lastDay > day -> "từ " + fmt.format(java.util.Date(e.begin))
            else -> fmt.format(java.util.Date(e.begin)) + " – " + fmt.format(java.util.Date(e.end))
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Mở trong lịch", onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(e.color)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(time, e.calendar).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One day to keep: "[25/12] name", with the lunar date under the name. A tap shows that day. */
@Composable
private fun NextRow(m: LunarMark, today: Long, red: Color, onClick: () -> Unit) {
    val date = LocalDate.ofEpochDay(m.epochDay)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = if (m.major) red else MaterialTheme.colorScheme.secondaryContainer,
                contentColor = if (m.major) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.width(48.dp),
            ) {
                Text(
                    Lunar.dayMonth(date),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(m.name, style = MaterialTheme.typography.titleMedium, color = if (m.major) red else MaterialTheme.colorScheme.onSurface)
        }
        Text(
            Lunar.lunarShort(m.lunar),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 58.dp),
        )
    }
}
