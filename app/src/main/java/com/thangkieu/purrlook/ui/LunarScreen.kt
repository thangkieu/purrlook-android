package com.thangkieu.purrlook.ui

import android.Manifest
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Chay
import com.thangkieu.purrlook.core.ChaySet
import com.thangkieu.purrlook.core.Lunar
import com.thangkieu.purrlook.core.LunarEvent
import com.thangkieu.purrlook.core.Repeat
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.PhoneLunar
import com.thangkieu.purrlook.work.Reminders
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** Cream text on the night cover. */
private val CoverInk = androidx.compose.ui.graphics.Color(0xFFF4EBD0)

/**
 * Lịch âm: the days you eat vegetarian, with reminders at 8 PM the evening before and 8 AM on the day,
 * and the lunar days you added, such as a giỗ, which can repeat every year or every month.
 */
@Composable
fun LunarScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Store.data(context).collectAsState(initial = null)
    val s = state ?: return
    var picking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<LunarEvent?>(null) }
    var allowed by remember { mutableStateOf(Reminders.allowed(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = Reminders.allowed(context)
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = Reminders.allowed(context) }
    // Asks once you turn on something that sends a reminder, if Android hasn't allowed notifications yet.
    val askIfNeeded = {
        if (!Reminders.allowed(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val snackbar = LocalSnackbar.current
    val save: ((AppState) -> AppState) -> Unit = { change ->
        scope.launch {
            Store.update(context, change)
            Reminders.schedule(context)
        }
    }

    val today = LocalDate.now()
    val todayDay = today.toEpochDay()
    val l = PhoneLunar.lunarOf(todayDay)
    val subtitle = "${Lunar.weekdayLong(today.dayOfWeek)} ${Lunar.dayMonth(today)}"

    // The night cover shows today's lunar day big, like the draft: "14", "tháng 11 · Bính Ngọ".
    PurrScreen("Lịch âm", subtitle, night = true, coverOverlay = {
        if (l != null) {
            Column(Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 14.dp)) {
                Text("${l.day}", style = MaterialTheme.typography.displaySmall.copy(fontSize = 44.sp, lineHeight = 46.sp), color = CoverInk)
                Text(
                    "tháng ${l.month}${if (l.leap) " nhuận" else ""} · ${Lunar.yearName(l.year)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = CoverInk,
                )
            }
        }
    }) {
        Section("Ăn chay", action = { TextButton(onClick = { picking = true }) { Text("${s.chaySet.label} ›") } }) {
            if (s.chaySet == ChaySet.Off || l == null) {
                Hint("Chọn những ngày bạn ăn chay để được nhắc vào tối hôm trước và sáng hôm đó.")
            } else {
                ChayMonth(s, todayDay)
            }
        }
        Section(contentPadding = 0.dp) {
            Toggle("Tối hôm trước", "Nhắc lúc ${clock(context, Chay.EVE)}", s.chayEve) { v ->
                if (v) askIfNeeded()
                save { it.copy(chayEve = v) }
            }
            RowDivider()
            Toggle("Sáng ngày ăn chay", "Nhắc lúc ${clock(context, Chay.MORNING)}", s.chayDay) { v ->
                if (v) askIfNeeded()
                save { it.copy(chayDay = v) }
            }
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Sự kiện âm lịch", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                AddButton("Thêm sự kiện") { editing = LunarEvent(UUID.randomUUID().toString(), "", day = 1, month = l?.month ?: 1, year = l?.year ?: today.year) }
            }
            ListCard {
                if (s.lunarEvents.isEmpty()) {
                    Hint("Chạm + để thêm một ngày theo lịch âm, như ngày giỗ hay cúng rằm.", Modifier.padding(16.dp))
                } else {
                    ReorderList(
                        items = s.lunarEvents,
                        key = { it.id },
                        onReorder = { ids -> save { st -> st.copy(lunarEvents = ids.mapNotNull { id -> st.lunarEvents.firstOrNull { it.id == id } }) } },
                        onDelete = { e ->
                            val at = s.lunarEvents.indexOfFirst { it.id == e.id }
                            save { st -> st.copy(lunarEvents = st.lunarEvents.filter { it.id != e.id }) }
                            scope.offerUndo(snackbar, "Đã xoá ${e.name}") {
                                save { st -> st.copy(lunarEvents = st.lunarEvents.toMutableList().apply { add(at.coerceIn(0, size), e) }) }
                            }
                            true
                        },
                        onClick = { editing = it },
                    ) { e -> EventRow(e, todayDay) }
                }
            }
            if (s.lunarEvents.isNotEmpty()) {
                Hint("Chạm để sửa. Vuốt sang trái để xoá, hoặc giữ ⋮⋮ và kéo để đổi thứ tự.", Modifier.padding(horizontal = 8.dp))
            }
        }

        val wants = (s.chaySet != ChaySet.Off && (s.chayEve || s.chayDay)) || s.lunarEvents.any { it.remindEve || it.remindDay }
        if (wants && !allowed) {
            Section {
                Text("Purrlook chưa được gửi thông báo, nên sẽ không có nhắc nhở.", style = MaterialTheme.typography.bodyMedium)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    OutlinedButton(onClick = { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Cho phép thông báo") }
                } else {
                    Hint("Bật thông báo cho Purrlook trong Cài đặt của điện thoại.")
                }
            }
        }
    }

    if (picking) {
        ChaySheet(s, onPick = { set, days ->
            if (set != ChaySet.Off) askIfNeeded()
            save { it.copy(chaySet = set, chayDays = days) }
        }, onClose = { picking = false })
    }
    editing?.let { e ->
        val isNew = s.lunarEvents.none { it.id == e.id }
        EventSheet(
            initial = e,
            isNew = isNew,
            today = todayDay,
            onSave = { ev ->
                if (ev.remindEve || ev.remindDay) askIfNeeded()
                save { st ->
                    if (st.lunarEvents.any { it.id == ev.id }) st.copy(lunarEvents = st.lunarEvents.map { if (it.id == ev.id) ev else it })
                    else st.copy(lunarEvents = st.lunarEvents + ev)
                }
            },
            onDelete = if (isNew) null else ({ save { st -> st.copy(lunarEvents = st.lunarEvents.filter { it.id != e.id }) } }),
            onClose = { editing = null },
        )
    }
}

/** "8:00 PM", or "20:00" on a phone set to the 24-hour clock. */
private fun clock(context: android.content.Context, t: LocalTime): String =
    if (DateFormat.is24HourFormat(context)) "%d:%02d".format(t.hour, t.minute)
    else "%d:%02d %s".format(if (t.hour % 12 == 0) 12 else t.hour % 12, t.minute, if (t.hour < 12) "AM" else "PM")

/** This lunar month's vegetarian days, the ones gone dimmed, and a line on today or the next one. */
@Composable
private fun ChayMonth(s: AppState, today: Long) {
    val l = PhoneLunar.lunarOf(today) ?: return
    val first = today - (l.day - 1)
    val len = Chay.monthLength(PhoneLunar, today, l)
    val days = Chay.days(s.chaySet, s.chayDays, len).sorted()
    val c = MaterialTheme.colorScheme
    Hint("${Lunar.monthName(l).replaceFirstChar { it.uppercase() }} · ${days.size} ngày")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (d in days) {
            val date = LocalDate.ofEpochDay(first + d - 1)
            val past = first + d - 1 < today
            val now = first + d - 1 == today
            Column(
                Modifier
                    .widthIn(min = 40.dp)
                    .background(if (now) c.primaryContainer else c.surfaceContainerLowest, RoundedCornerShape(10.dp))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("$d", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (past) c.onSurfaceVariant.copy(alpha = 0.5f) else c.onSurface)
                Text("${Lunar.weekdayShort(date.dayOfWeek)} ${Lunar.dayMonth(date)}", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            }
        }
    }
    val line = if (Chay.isChay(PhoneLunar, today, s.chaySet, s.chayDays)) {
        "Hôm nay ăn chay · ${l.day}/${l.month} âm"
    } else {
        Chay.nextChay(PhoneLunar, today + 1, s.chaySet, s.chayDays)?.let { n ->
            val nl = PhoneLunar.lunarOf(n)!!
            val date = LocalDate.ofEpochDay(n)
            "Ngày chay tới: ${Lunar.dayName(nl.day)}, ${Lunar.weekdayLong(date.dayOfWeek)} ${Lunar.dayMonth(date)}" + if (n == today + 1) " (mai)" else ""
        } ?: "Không có ngày chay trong hai tháng tới."
    }
    Text(line, style = MaterialTheme.typography.bodyMedium, color = c.onPrimaryContainer, modifier = Modifier.fillMaxWidth().background(c.primaryContainer.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(10.dp))
}

/** One event: its name, its lunar date and repeat, and the next solar date it falls on. */
@Composable
private fun EventRow(e: LunarEvent, today: Long) {
    val next = Chay.next(PhoneLunar, today, e)
    val nextText = next?.let { n ->
        val d = LocalDate.ofEpochDay(n)
        if (n == today) "hôm nay" else Lunar.dayMonthYear(d)
    } ?: "không có trong năm tới"
    ListItem(
        headlineContent = { Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text("${e.when_} · $nextText") },
        trailingContent = if (e.remindEve || e.remindDay) ({ Icon(Icons.Filled.Notifications, contentDescription = "Có nhắc", modifier = Modifier.size(18.dp)) }) else null,
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    )
}

/** Picks the set of vegetarian days, or your own days under Tự chọn. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChaySheet(s: AppState, onPick: (ChaySet, List<Int>) -> Unit, onClose: () -> Unit) {
    var set by remember { mutableStateOf(s.chaySet) }
    var custom by remember { mutableStateOf(s.chayDays.toSet()) }
    PurrSheet("Ngày ăn chay", onClose) { close ->
        ListCard {
            ChaySet.entries.forEachIndexed { i, option ->
                if (i > 0) RowDivider()
                val days = when (option) {
                    ChaySet.Off -> "Tắt nhắc nhở ăn chay"
                    ChaySet.Custom -> "Chọn từng ngày"
                    else -> option.days.joinToString(" · ")
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .selectable(selected = set == option, role = Role.RadioButton) { set = option; onPick(option, custom.sorted()) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = set == option, onClick = null)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(option.label, style = MaterialTheme.typography.bodyLarge)
                        Hint(days)
                    }
                }
            }
        }
        if (set == ChaySet.Custom) {
            Hint("Chạm để bật hoặc tắt từng ngày âm lịch.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (d in 1..30) {
                    FilterChip(
                        selected = d in custom,
                        onClick = {
                            custom = if (d in custom) custom - d else custom + d
                            onPick(ChaySet.Custom, custom.sorted())
                        },
                        label = { Text("$d") },
                    )
                }
            }
        }
        Hint("Tháng thiếu (29 ngày): những ngày cuối tháng lùi sớm một ngày, nên số ngày ăn chay vẫn giữ nguyên. Thập trai khi đó là … 27 · 28 · 29.")
        SheetButton("Xong", onClick = close)
    }
}

/** Adds or edits one lunar event. */
@Composable
private fun EventSheet(initial: LunarEvent, isNew: Boolean, today: Long, onSave: (LunarEvent) -> Unit, onDelete: (() -> Unit)?, onClose: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var dayText by remember { mutableStateOf(if (isNew) "" else initial.day.toString()) }
    var monthText by remember { mutableStateOf(initial.month.toString()) }
    var yearText by remember { mutableStateOf(initial.year.toString()) }
    var repeat by remember { mutableStateOf(initial.repeat) }
    var leapToo by remember { mutableStateOf(initial.leapToo) }
    var eve by remember { mutableStateOf(initial.remindEve) }
    var morning by remember { mutableStateOf(initial.remindDay) }

    val day = dayText.toIntOrNull()?.takeIf { it in 1..30 }
    val month = monthText.toIntOrNull()?.takeIf { it in 1..12 }
    val year = yearText.toIntOrNull()?.takeIf { it in 1900..2100 }
    val ok = name.isNotBlank() && day != null && (repeat == Repeat.Monthly || month != null) && (repeat != Repeat.Once || year != null)
    val event = if (ok) initial.copy(
        name = name.trim(), day = day!!, month = month ?: initial.month, repeat = repeat,
        year = year ?: initial.year, leapToo = leapToo && repeat == Repeat.Yearly, remindEve = eve, remindDay = morning,
    ) else null

    PurrSheet(if (isNew) "Sự kiện mới" else "Sửa sự kiện", onClose) { close ->
        OutlinedTextField(name, { name = it.take(40) }, label = { Text("Tên") }, placeholder = { Text("Giỗ ông nội") }, singleLine = true, shape = FieldShape, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                dayText, { dayText = it.filter(Char::isDigit).take(2) }, label = { Text("Ngày âm") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), isError = dayText.isNotEmpty() && day == null,
                shape = FieldShape, colors = fieldColors(), modifier = Modifier.weight(1f),
            )
            if (repeat != Repeat.Monthly) {
                OutlinedTextField(
                    monthText, { monthText = it.filter(Char::isDigit).take(2) }, label = { Text("Tháng âm") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), isError = monthText.isNotEmpty() && month == null,
                    shape = FieldShape, colors = fieldColors(), modifier = Modifier.weight(1f),
                )
            }
            if (repeat == Repeat.Once) {
                OutlinedTextField(
                    yearText, { yearText = it.filter(Char::isDigit).take(4) }, label = { Text("Năm") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), isError = year == null,
                    shape = FieldShape, colors = fieldColors(), modifier = Modifier.weight(1f),
                )
            }
        }
        Text("Lặp lại", style = MaterialTheme.typography.labelLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            Repeat.entries.forEachIndexed { i, r ->
                SegmentedButton(
                    selected = repeat == r,
                    onClick = { repeat = r },
                    shape = SegmentedButtonDefaults.itemShape(i, Repeat.entries.size),
                ) { Text(r.label) }
            }
        }
        val next = event?.let { Chay.next(PhoneLunar, today, it) }
        if (event != null) {
            val line = next?.let { n ->
                val d = LocalDate.ofEpochDay(n)
                val nl = PhoneLunar.lunarOf(n)!!
                "Lần tới: ${Lunar.weekdayLong(d.dayOfWeek)} ${Lunar.dayMonthYear(d)} (${nl.day}/${nl.month}${if (nl.leap) " nhuận" else ""} ${Lunar.yearName(nl.year)})"
            } ?: "Ngày này không có trong khoảng một năm tới."
            Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(10.dp))
        }
        ListCard {
            if (repeat == Repeat.Yearly) {
                Toggle("Cả tháng nhuận", "Năm có tháng ${monthText.ifBlank { "này" }} nhuận thì nhắc cả hai lần", leapToo) { leapToo = it }
                RowDivider()
            }
            Toggle("Nhắc tối hôm trước", "Lúc ${clock(LocalContext.current, Chay.EVE)}", eve) { eve = it }
            RowDivider()
            Toggle("Nhắc sáng hôm đó", "Lúc ${clock(LocalContext.current, Chay.MORNING)}", morning) { morning = it }
        }
        Hint("Ngày 30 mà tháng đó chỉ có 29 ngày thì nhắc vào ngày 29.")
        SheetButton("Lưu", enabled = event != null, onClick = { onSave(event!!); close() })
        if (onDelete != null) SheetButton("Xoá sự kiện", danger = true, onClick = { onDelete(); close() })
    }
}
