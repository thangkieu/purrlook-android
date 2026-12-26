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
import androidx.compose.ui.draw.clip
import com.thangkieu.purrlook.R
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Chay
import com.thangkieu.purrlook.core.ChaySet
import com.thangkieu.purrlook.core.Lunar
import com.thangkieu.purrlook.core.LunarEvent
import com.thangkieu.purrlook.core.Repeat
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.LunarWidget
import com.thangkieu.purrlook.widgets.PhoneLunar
import com.thangkieu.purrlook.work.LunarCalendarWorker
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
fun LunarScreen(s: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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
            LunarCalendarWorker.now(context)
            // The widget lists these events too.
            runCatching { LunarWidget().updateAll(context) }
        }
    }

    val today = LocalDate.now()
    val todayDay = today.toEpochDay()
    val l = PhoneLunar.lunarOf(todayDay)
    // As drafted: "Thứ ba 22/12 · ngày mai Rằm" when Rằm or mùng 1 is today or tomorrow.
    val tomorrow = PhoneLunar.lunarOf(todayDay + 1)
    val soon = when {
        l?.day == 15 -> "hôm nay Rằm"
        l?.day == 1 -> "hôm nay mùng 1"
        tomorrow?.day == 15 -> "ngày mai Rằm"
        tomorrow?.day == 1 -> "ngày mai mùng 1"
        else -> null
    }
    val subtitle = "${Lunar.weekdayLong(today.dayOfWeek)} ${Lunar.dayMonth(today)}" + (soon?.let { " · $it" } ?: "")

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
        ChayCard(s, todayDay, clockEve = clock(context, Chay.EVE), clockDay = clock(context, Chay.MORNING)) { picking = true }

        Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Sự kiện âm lịch", style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold), modifier = Modifier.weight(1f))
            AddButton("Thêm sự kiện") { editing = LunarEvent(UUID.randomUUID().toString(), "", day = 1, month = l?.month ?: 1, year = l?.year ?: today.year) }
        }
        if (s.lunarEvents.isEmpty()) {
            AddCard("Thêm một ngày theo lịch âm") { editing = LunarEvent(UUID.randomUUID().toString(), "", day = 1, month = l?.month ?: 1, year = l?.year ?: today.year) }
        } else {
            // As drafted: each event is a pastel card with a little cat sitting on its top edge.
            ReorderList(
                items = s.lunarEvents,
                key = { it.id },
                cards = true,
                cardColor = { pastel(EVENT_TINTS[it % EVENT_TINTS.size]) },
                cardPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 12.dp),
                overhang = 30.dp,
                decoration = { _, i ->
                    Image(
                        painterResource(if (i % 2 == 0) R.drawable.ic_cat_calm else R.drawable.ic_cat_happy),
                        contentDescription = null,
                        modifier = Modifier.size(width = 48.dp, height = 40.dp),
                    )
                },
                onReorder = { ids -> save { st -> st.copy(lunarEvents = ids.mapNotNull { id -> st.lunarEvents.firstOrNull { it.id == id } }) } },
                onDelete = { e ->
                    save { st -> st.copy(lunarEvents = st.lunarEvents.filter { it.id != e.id }) }
                    true
                },
                confirm = { e -> "Xoá ${e.name.ifBlank { "sự kiện này" }}?" to "Sự kiện và nhắc nhở của nó sẽ bị xoá." },
                onClick = { editing = it },
            ) { e -> EventRow(e, todayDay) }
            Hint("Chạm để sửa. Giữ để đổi thứ tự, vuốt sang trái rồi chạm Delete để xoá.", Modifier.padding(horizontal = 6.dp))
        }

        val wants = (s.chaySet != ChaySet.Off && (s.chayEve || s.chayDay)) || s.lunarEvents.any { it.remindEve || it.remindDay }
        if (wants && !allowed) {
            Section {
                Text("Purr Widgets chưa được gửi thông báo, nên sẽ không có nhắc nhở.", style = MaterialTheme.typography.bodyMedium)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    OutlinedButton(onClick = { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Cho phép thông báo") }
                } else {
                    Hint("Bật thông báo cho Purr Widgets trong Cài đặt của điện thoại.")
                }
            }
        }
    }

    if (picking) {
        ChaySheet(
            s,
            eve = s.chayEve,
            morning = s.chayDay,
            onPick = { set, days ->
                if (set != ChaySet.Off) askIfNeeded()
                save { it.copy(chaySet = set, chayDays = days) }
            },
            onReminders = { eve, morning ->
                if (eve || morning) askIfNeeded()
                save { it.copy(chayEve = eve, chayDay = morning) }
            },
            onClose = { picking = false },
        )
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

/** Event cards take turns in lavender, sage, sky and peach, as drafted. */
private val EVENT_TINTS = listOf(3, 0, 1, 4)

/**
 * The butter card as drafted: "Ăn chay · Thập trai" with Đổi ›, the next six vegetarian days (today
 * in ink), and a bell line saying when the reminders come. Tap the card to change the set or reminders.
 */
@Composable
private fun ChayCard(s: AppState, today: Long, clockEve: String, clockDay: String, onChange: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val on = s.chaySet != ChaySet.Off
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(butter()).clickable(onClickLabel = "Đổi ngày ăn chay", onClick = onChange)
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (on) "Ăn chay · ${s.chaySet.label}" else "Ăn chay",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                color = c.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(if (on) "Đổi ›" else "Chọn ›", style = MaterialTheme.typography.labelLarge, color = rust())
        }
        if (!on) {
            Text("Chọn những ngày bạn ăn chay để được nhắc vào tối hôm trước và sáng hôm đó.", style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = c.onSurfaceVariant)
        } else {
            ChayDays(s, today, clockEve, clockDay)
        }
    }
}

/** The next six vegetarian days and the reminder line, inside the butter card. */
@Composable
private fun ChayDays(s: AppState, today: Long, clockEve: String, clockDay: String) {
    val c = MaterialTheme.colorScheme
        // The next six vegetarian days from today, across months.
        val days = remember(s.chaySet, s.chayDays, today) {
            buildList {
                var from = today
                while (size < 6) {
                    val n = Chay.nextChay(PhoneLunar, from, s.chaySet, s.chayDays) ?: break
                    add(n)
                    from = n + 1
                }
            }
        }
        if (days.isEmpty()) {
            Text("Không có ngày chay trong hai tháng tới.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                days.forEach { n ->
                    val now = n == today
                    val date = LocalDate.ofEpochDay(n)
                    val lunar = PhoneLunar.lunarOf(n)
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (now) c.onSurface else c.surfaceContainerLowest.copy(alpha = 0.6f)).padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "${lunar?.day ?: ""}",
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.ExtraBold),
                            color = if (now) c.surface else c.onSurface,
                        )
                        Text(
                            "${Lunar.weekdayShort(date.dayOfWeek)} ${Lunar.dayMonth(date)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = (if (now) c.surface else c.onSurface).copy(alpha = 0.8f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(R.drawable.ic_bell), contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Text(
                when {
                    s.chayEve && s.chayDay -> "Nhắc $clockEve tối hôm trước và $clockDay sáng hôm đó"
                    s.chayEve -> "Nhắc $clockEve tối hôm trước"
                    s.chayDay -> "Nhắc $clockDay sáng hôm đó"
                    else -> "Không nhắc. Chạm để bật nhắc nhở."
                },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = c.onSurfaceVariant,
            )
        }
}

/** One event card's text: its name, then its lunar date and repeat, and the next solar date it falls on. */
@Composable
private fun EventRow(e: LunarEvent, today: Long) {
    val next = Chay.next(PhoneLunar, today, e)
    val nextText = next?.let { n ->
        val d = LocalDate.ofEpochDay(n)
        when (n) {
            today -> "hôm nay"
            today + 1 -> "mai, ${Lunar.weekdayShort(d.dayOfWeek)} ${Lunar.dayMonth(d)}"
            else -> "${Lunar.weekdayShort(d.dayOfWeek)} ${Lunar.dayMonthYear(d)}"
        }
    } ?: "không có trong năm tới"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.ExtraBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${e.when_} · $nextText", style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (e.remindEve || e.remindDay) Icon(painterResource(R.drawable.ic_bell), contentDescription = "Có nhắc", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

/** Picks the set of vegetarian days, or your own days under Tự chọn. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChaySheet(
    s: AppState,
    eve: Boolean,
    morning: Boolean,
    onPick: (ChaySet, List<Int>) -> Unit,
    onReminders: (eve: Boolean, morning: Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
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
        if (set != ChaySet.Off) {
            Text("Nhắc nhở", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), modifier = Modifier.padding(top = 4.dp))
            ListCard {
                Toggle("Tối hôm trước", "Nhắc lúc ${clock(context, Chay.EVE)}", eve) { v -> onReminders(v, morning) }
                RowDivider()
                Toggle("Sáng ngày ăn chay", "Nhắc lúc ${clock(context, Chay.MORNING)}", morning) { v -> onReminders(eve, v) }
            }
        }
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
