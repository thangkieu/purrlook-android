package com.thangkieu.purrlook.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.ColorFilter
import com.thangkieu.purrlook.data.PhoneCalendar
import com.thangkieu.purrlook.work.CalendarWatch
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.Visibility
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.glance.visibility
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.Lunar
import com.thangkieu.purrlook.core.Chay
import com.thangkieu.purrlook.core.LunarDate
import com.thangkieu.purrlook.core.LunarEvent
import com.thangkieu.purrlook.core.LunarMark
import com.thangkieu.purrlook.core.LunarSource
import com.thangkieu.purrlook.core.LunarTable
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import androidx.glance.color.ColorProvider as DayNight

/**
 * The lunar calendar the app and widgets use: the Vietnamese calendar for UTC+7 ([VietLunar]). Before
 * build 80 this was ICU's Chinese calendar (UTC+8), which put a few months a day apart from Vietnamese
 * calendars, Tết Đinh Mùi (6/2/2027) among them. The table stays as a fallback.
 */
object PhoneLunar : LunarSource {
    /**
     * Each date is worked out once and kept: one drawing asks for a few hundred dates, and Glance
     * draws every size the widget may take.
     */
    private val known = java.util.concurrent.ConcurrentHashMap<Long, Optional>()
    private class Optional(val value: LunarDate?)

    override fun lunarOf(epochDay: Long): LunarDate? {
        known[epochDay]?.let { return it.value }
        val value = com.thangkieu.purrlook.core.VietLunar.lunarOf(epochDay) ?: LunarTable.lunarOf(epochDay)
        if (known.size > 4000) known.clear()
        known[epochDay] = Optional(value)
        return value
    }

    /** Works out a month's dates ahead, plus a week either side, so the next tap draws from what's kept. */
    fun warm(first: LocalDate) {
        val from = first.toEpochDay() - 7
        for (n in from..from + 45) lunarOf(n)
    }
}

/** The calendar's colours in the Purr suite look, with a dark twin; Light, Dark or the phone's setting as Purr Widgets' theme says. */
private class Ink(mode: ThemeMode) {
    private val m = mode
    private fun c(day: Long, night: Long): ColorProvider = when (m) {
        ThemeMode.System -> DayNight(day = Color(day), night = Color(night))
        ThemeMode.Light -> ColorProvider(Color(day))
        ThemeMode.Dark -> ColorProvider(Color(night))
    }
    // The Purr suite's colours: white card and ink, rust for the day and the feasts, peach and butter tints.
    val ground = c(0xFFFFFFFF, 0xFF181F23)
    val ink = c(0xFF33292B, 0xFFEDE8DF)
    val soft = c(0xFF5F5255, 0xFFA8A196)
    val muted = c(0xFF6E6265, 0xFF9A938A)
    val box = c(0xFFF1EEF0, 0xFF232E34)
    val accent = c(0xFFA9432A, 0xFFFF9F7F)
    val onAccent = c(0xFFFFFFFF, 0xFF111619)
    val tint = c(0xFFF8D3C0, 0xFF3F2C24)
    val onTint = c(0xFF6E2512, 0xFFFFDBCF)
    val dot = c(0xFFD98C76, 0xFFB8705C)
    val butter = c(0xFFF7E1A0, 0xFF3E3722)
}

/** Today, its lunar date and the days to keep, worked out once per drawing. */
private class Today(
    val src: LunarSource,
    val phone: Map<Long, List<Int>> = emptyMap(),
    val chay: Boolean = false,
    val own: List<LunarEvent> = emptyList(),
) {
    val date: LocalDate = LocalDate.now(ZoneId.systemDefault())
    val n: Long = date.toEpochDay()
    val lunar: LunarDate? = src.lunarOf(n)
    val marks: List<LunarMark> = Lunar.upcoming(src, n, events = own)

    /** Everything on [day], the events you added included. */
    fun on(day: Long): List<LunarMark> = Lunar.marksOn(src, day, own)
}

private val OFFSET = intPreferencesKey("offset")
private val WEEK = intPreferencesKey("week")
private val SEL = longPreferencesKey("sel")
private val STEP = ActionParameters.Key<Int>("step")
private val BY_WEEK = ActionParameters.Key<Boolean>("byWeek")
private val DAY = ActionParameters.Key<Long>(LunarDayActivity.EXTRA_DAY)

private const val EMPTY = "Không có ngày lễ trong 30 ngày tới"

/**
 * Vietnamese lunar calendar: today's lunar date, a week or a month of solar dates with Mùng 1, Rằm
 * the Buddhist days and the lunar events you added marked, and the days to keep in the next 30 days. Offline, no permissions.
 */
class LunarWidget : GlanceAppWidget() {
    // Drawn at the widget's real size, so nothing is dropped for room the widget actually has,
    // and only one or two layouts are worked out per change.
    override val sizeMode = SizeMode.Exact

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = Store.get(context)
        // Phone events on: redraw when the phone's calendar changes.
        runCatching { CalendarWatch.schedule(context) }
        provideContent {
            val state by Store.data(context).collectAsState(initial = first)
            val prefs = currentState<Preferences>()
            val offset = prefs[OFFSET] ?: 0
            val week = prefs[WEEK] ?: 0
            val phone = if (state.phoneEvents) phoneDots(context, offset, week, state.hiddenCalendars) else emptyMap()
            val chay = runCatching { Chay.isChay(PhoneLunar, LocalDate.now().toEpochDay(), state.chaySet, state.chayDays) }.getOrDefault(false)
            LunarContent(Ink(state.themeMode), offset, week, prefs[SEL], phone, chay, state.lunarEvents)
        }
    }
}

class LunarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LunarWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Midnight.schedule(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        Midnight.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        Midnight.cancel(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Midnight.ACTION, Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.Default).launch {
                    try {
                        runCatching { LunarWidget().updateAll(context) }
                        Midnight.schedule(context)
                    } finally {
                        pending.finish()
                    }
                }
            }
            else -> super.onReceive(context, intent)
        }
    }
}

/** Redraws the lunar widgets just after each local midnight. Not a wake-up alarm: it waits until the phone is in use. */
/** Event colours for every date any layout can show with this month and week offset. */
private fun phoneDots(context: Context, offset: Int, week: Int, hidden: List<Long>): Map<Long, List<Int>> {
    if (!PhoneCalendar.allowed(context)) return emptyMap()
    val today = LocalDate.now(ZoneId.systemDefault())
    val month = today.withDayOfMonth(1).plusMonths(offset.toLong())
    val weekStart = today.plusWeeks(week.toLong())
    val from = minOf(month.minusDays(7), weekStart.minusDays(7), today.minusDays(7)).toEpochDay()
    val to = maxOf(month.plusMonths(1).plusDays(7), weekStart.plusDays(21), today.plusDays(21)).toEpochDay()
    return runCatching { PhoneCalendar.dotsCached(context, from, to, hidden) }.getOrDefault(emptyMap())
}

private object Midnight {
    const val ACTION = "com.thangkieu.purrlook.LUNAR_MIDNIGHT"

    private fun intent(context: Context) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, LunarWidgetReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(context: Context) {
        val zone = ZoneId.systemDefault()
        val next = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() + 5_000
        runCatching { context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, next, intent(context)) }
    }

    fun cancel(context: Context) {
        runCatching { context.getSystemService(AlarmManager::class.java).cancel(intent(context)) }
    }
}

/** ‹ and › move a month (or a week on the wide widget), ↺ goes back to today; each clears the picked date. */
class LunarNav : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val step = parameters[STEP] ?: 0
        val byWeek = parameters[BY_WEEK] ?: false
        var offset = 0
        updateAppWidgetState(context, glanceId) { p ->
            if (step == 0) {
                p[OFFSET] = 0
                p[WEEK] = 0
            } else if (byWeek) {
                p[WEEK] = ((p[WEEK] ?: 0) + step).coerceIn(-104, 104)
            } else {
                offset = ((p[OFFSET] ?: 0) + step).coerceIn(-24, 24)
                p[OFFSET] = offset
            }
            p.remove(SEL)
            Unit
        }
        val first = LocalDate.now(ZoneId.systemDefault()).withDayOfMonth(1)
        PhoneLunar.warm(first.plusMonths(offset.toLong()))
        LunarWidget().update(context, glanceId)
        // The months either side, so the next tap is quick too.
        PhoneLunar.warm(first.plusMonths(offset + 1L))
        PhoneLunar.warm(first.plusMonths(offset - 1L))
    }
}

/** A tap on a date shows it in the header; a second tap on the same date goes back to today. */
class LunarPick : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val day = parameters[DAY] ?: return
        updateAppWidgetState(context, glanceId) { p ->
            if (p[SEL] == day) {
                p.remove(SEL)
            } else {
                p[SEL] = day
            }
            Unit
        }
        LunarWidget().update(context, glanceId)
    }
}

// ---- Drawing ----

@Composable
private fun LunarContent(k: Ink, offset: Int, week: Int, sel: Long?, phone: Map<Long, List<Int>>, chay: Boolean, own: List<LunarEvent>) {
    val size = LocalSize.current
    val w = size.width.value
    val h = size.height.value
    val pad = if (w < 150 || h < 130) 16f else 20f
    val t = Today(PhoneLunar, phone, chay, own)
    Box(
        GlanceModifier.fillMaxSize().background(k.ground).cornerRadius(24.dp).padding(pad.dp),
    ) {
        val iw = w - 2 * pad
        val ih = h - 2 * pad
        when {
            w < 250 && h < 280 -> Small(t, k, iw, ih)
            h < 280 -> Wide(t, k, iw, ih, week)
            w < 250 -> Tall(t, k, iw, ih)
            else -> Large(t, k, iw, ih, h, offset, sel)
        }
    }
}

@Composable
private fun T(
    text: String,
    sp: Int,
    color: ColorProvider,
    weight: FontWeight = FontWeight.Normal,
    lines: Int = 1,
    modifier: GlanceModifier = GlanceModifier,
    align: TextAlign = TextAlign.Start,
) {
    Text(text, modifier, TextStyle(color = color, fontSize = sp.sp, fontWeight = weight, textAlign = align), lines)
}

private fun heroOf(l: LunarDate?) = l?.let { Lunar.dayName(it.day) } ?: "Âm lịch"
private fun monthOf(l: LunarDate?) = l?.let { Lunar.monthName(it) } ?: "Ngoài phạm vi"

/** "Thứ hai, 14/12", "T2, 14/12", or with the year. */
private fun labels(date: LocalDate, year: Boolean): List<String> {
    val dm = if (year) Lunar.dayMonthYear(date) else Lunar.dayMonth(date)
    return listOf(Lunar.weekdayLong(date.dayOfWeek) + ", " + dm, Lunar.weekdayShort(date.dayOfWeek) + ", " + dm, dm)
}

/** The lunar month line, without " âm lịch" when it doesn't fit. */
private fun monthLine(l: LunarDate?, width: Float): String =
    if (l == null) "Ngoài phạm vi" else Lunar.firstFitting(listOf(Lunar.monthName(l) + " âm lịch", Lunar.monthName(l)), width, 15f)

/**
 * "Mùng 8" big and red, then "tháng 11" in its own size and colour on the same row when both fit;
 * otherwise the month goes on the row under. Returns the height used.
 */
@Composable
private fun HeroLine(l: LunarDate?, k: Ink, iw: Float, heroSp: Int): Float {
    val hero = heroOf(l)
    val rest = iw - hero.length * heroSp * 0.58f - 8f
    val oneRow = l != null && Lunar.fits(Lunar.monthName(l), rest, 15f)
    return if (oneRow) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            T(hero, heroSp, k.accent, FontWeight.Bold)
            Spacer(GlanceModifier.width(8.dp))
            T(monthLine(l, rest), 15, k.ink, FontWeight.Medium, modifier = GlanceModifier.padding(bottom = (heroSp / 7).dp))
        }
        heroSp + 10f
    } else {
        T(hero, heroSp, k.accent, FontWeight.Bold)
        T(monthLine(l, iw), 15, k.ink, FontWeight.Medium)
        heroSp + 10f + 20f
    }
}

/** Label, hero and lunar month, at the top of the small and tall widgets. */
@Composable
private fun Head(t: Today, k: Ink, iw: Float): Float {
    val narrow = iw < 150
    T(Lunar.firstFitting(labels(t.date, false).take(2), iw, 15f), 15, k.soft)
    return 20f + HeroLine(t.lunar, k, iw, if (narrow) 28 else 34)
}

@Composable
private fun Small(t: Today, k: Ink, iw: Float, ih: Float) {
    Column(GlanceModifier.fillMaxSize()) {
        var used = Head(t, k, iw)
        if (t.chay) {
            // As drafted: a butter chip on a vegetarian day.
            Spacer(GlanceModifier.height(4.dp))
            Box(GlanceModifier.background(k.butter).cornerRadius(10.dp).padding(horizontal = 9.dp, vertical = 2.dp)) {
                T("Ăn chay hôm nay", 12, k.ink, FontWeight.Medium)
            }
            used += 26f
        }
        // Today's commemoration and your own events; Mùng 1 and Rằm stay in the list.
        val top = t.on(t.n).filter { it.major || it.own }
        val feast = Lunar.joined(top)
        if (feast != null) {
            Spacer(GlanceModifier.height(4.dp))
            T(feast.name, 15, k.accent, FontWeight.Medium, lines = 2)
            used += 24f
        }
        val rest = t.marks.filter { it !in top }
        val pitch = pitchFor(rest, iw, wide = false)
        val room = ih - used - 8f
        if (rest.isNotEmpty() && room >= pitch * minOf(rest.size, 2)) {
            Spacer(GlanceModifier.height(8.dp))
            Rows(rest, t, k, iw, wide = false, pitch = pitch, modifier = GlanceModifier.fillMaxWidth().defaultWeight())
        } else if (feast == null) {
            Spacer(GlanceModifier.height(6.dp))
            val next = rest.firstOrNull()
            if (next != null) T(next.name + " · " + Lunar.dayMonth(LocalDate.ofEpochDay(next.epochDay)), 15, k.accent, FontWeight.Medium, lines = 3)
            else T(EMPTY, 13, k.soft, lines = 3)
        }
    }
}

@Composable
private fun Wide(t: Today, k: Ink, iw: Float, ih: Float, weekOffset: Int) {
    val start = t.date.plusWeeks(weekOffset.toLong())
    val cellW = iw / 7
    if (ih + 40 >= 150) {
        // The upcoming day stays longest: drop the date label, then the foot, then the weekday heads,
        // until the dates have room. Two weeks when there's room for both.
        val foot = Lunar.soon(Lunar.headline(t.marks), t.n)
        var showFoot = foot != null
        var showLabel = true
        var showHeads = true
        fun cells() = ih - 38f - (if (showLabel) 20f else 0f) - 8f - (if (showHeads) 20f else 0f) - (if (showFoot) 22f else 0f)
        if (cells() < 32f) showLabel = false
        if (cells() < 32f) showFoot = false
        if (cells() < 28f) showHeads = false
        val weeks = if (cells() >= 2 * 36f) 2 else 1
        val cellH = (cells() / weeks).coerceIn(20f, 48f)
        val buttons = 3 * 30f + 2 * 6f + 8f
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(GlanceModifier.defaultWeight(), verticalAlignment = Alignment.Bottom) {
                    val hero = heroOf(t.lunar)
                    T(hero, 28, k.accent, FontWeight.Bold)
                    Spacer(GlanceModifier.width(8.dp))
                    T(monthLine(t.lunar, iw - buttons - hero.length * 28 * 0.58f - 8), 15, k.ink, FontWeight.Medium, modifier = GlanceModifier.padding(bottom = 4.dp))
                }
                NavButtons(k, reset = weekOffset != 0, byWeek = true)
            }
            if (showLabel) {
                val label = if (weekOffset == 0) {
                    Lunar.firstFitting(labels(t.date, false).take(2), iw, 15f)
                } else {
                    val monday = Lunar.week(start).first()
                    "Tuần " + Lunar.dayMonth(monday) + " – " + Lunar.dayMonth(monday.plusDays(7L * weeks - 1))
                }
                T(label, 15, k.soft)
            }
            Spacer(GlanceModifier.height(8.dp))
            if (showHeads) Heads(k)
            repeat(weeks) { w ->
                Row(GlanceModifier.fillMaxWidth()) {
                    Lunar.week(start.plusWeeks(w.toLong())).forEach { d ->
                        DayCell(d, t, k, cellW, cellH, picked = false, tap = cellH >= 24f, modifier = GlanceModifier.defaultWeight().height(cellH.dp))
                    }
                }
            }
            if (showFoot) {
                Spacer(GlanceModifier.defaultWeight())
                T(foot!!, 13, k.accent, FontWeight.Medium)
            }
        }
    } else {
        // Flat: one red line, then the dates.
        val week = Lunar.week(t.date)
        val lunarText = t.lunar?.let { Lunar.dayName(it.day) + " " + Lunar.monthName(it) } ?: "Âm lịch"
        val line = Lunar.firstFitting(labels(t.date, false).map { "$lunarText · $it" } + lunarText, iw, 15f)
        val heads = ih - 20f - 18f >= 28f
        val cellH = (ih - 20f - (if (heads) 18f else 0f)).coerceIn(20f, 48f)
        Column(GlanceModifier.fillMaxSize()) {
            T(line, 15, k.accent, FontWeight.Medium)
            Spacer(GlanceModifier.defaultWeight())
            if (heads) Heads(k)
            Row(GlanceModifier.fillMaxWidth()) {
                week.forEach { d -> DayCell(d, t, k, cellW, cellH, picked = false, tap = cellH >= 24f, modifier = GlanceModifier.defaultWeight().height(cellH.dp)) }
            }
        }
    }
}

@Composable
private fun Tall(t: Today, k: Ink, iw: Float, ih: Float) {
    Column(GlanceModifier.fillMaxSize()) {
        Head(t, k, iw)
        t.lunar?.let { T("năm " + Lunar.yearName(it.year), 15, k.soft) }
        Spacer(GlanceModifier.height(12.dp))
        if (t.marks.isEmpty()) {
            T(EMPTY, 13, k.soft, lines = 3)
        } else {
            Rows(t.marks, t, k, iw, wide = false, pitch = pitchFor(t.marks, iw, wide = false), modifier = GlanceModifier.fillMaxWidth().defaultWeight())
        }
    }
}

@Composable
private fun Large(t: Today, k: Ink, iw: Float, ih: Float, h: Float, offset: Int, sel: Long?) {
    val shown = t.date.withDayOfMonth(1).plusMonths(offset.toLong())
    val focus = sel?.let { LocalDate.ofEpochDay(it) } ?: if (offset != 0) shown else t.date
    val fn = focus.toEpochDay()
    val fl = t.src.lunarOf(fn)
    val reset = offset != 0 || sel != null
    val buttons = 3 * 30f + 2 * 6f + 8f
    val grid = Lunar.monthGrid(shown.year, shown.monthValue)
    val panelRows = if (h >= 480) minOf(3, ((h * 0.28f - 16f) / 44f).toInt().coerceAtLeast(1), t.marks.size.coerceAtLeast(1)) else 0
    val heroOneRow = fl != null && Lunar.fits(Lunar.monthName(fl), iw - heroOf(fl).length * 28 * 0.58f - 8f, 15f)
    val header = if (h >= 380) 30f + 38f + (if (heroOneRow) 0f else 20f) + 6f + 36f else 40f
    val gridH = ih - header - 8f - (if (panelRows > 0) panelRows * 44f + 24f else 0f)
    val cellH = (gridH - 20f) / grid.size
    val cellW = iw / 7
    Column(GlanceModifier.fillMaxSize()) {
        if (h >= 380) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                T(Lunar.firstFitting(labels(focus, true), iw - buttons, 15f), 15, k.soft, modifier = GlanceModifier.defaultWeight())
                NavButtons(k, reset)
            }
            HeroLine(fl, k, iw, 28)
            Spacer(GlanceModifier.height(6.dp))
            val mark = Lunar.joined(t.on(fn))
            val line = if (fn == t.n) {
                mark?.let { "Hôm nay: ${it.name}" } ?: Lunar.soon(Lunar.headline(t.marks), t.n).orEmpty()
            } else {
                Lunar.focusLine(mark, fn, t.n)
            }
            T(line, 13, if (fn == t.n || mark != null) k.accent else k.soft, FontWeight.Medium, lines = 2)
        } else {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    T(fl?.let { Lunar.dayName(it.day) + " " + Lunar.monthName(it) } ?: "Âm lịch", 15, k.accent, FontWeight.Medium)
                    T(Lunar.firstFitting(labels(focus, true), iw - buttons, 13f), 13, k.soft)
                }
                NavButtons(k, reset)
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
            Heads(k)
            val tap = cellW >= 32f && cellH >= 32f
            grid.forEach { week ->
                Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    week.forEach { d ->
                        DayCell(
                            d, t, k, cellW, cellH,
                            picked = d != null && d.toEpochDay() == sel,
                            tap = tap,
                            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                        )
                    }
                }
            }
        }
        if (panelRows > 0) {
            Spacer(GlanceModifier.height(8.dp))
            Column(
                GlanceModifier.fillMaxWidth().background(k.box).cornerRadius(16.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                if (t.marks.isEmpty()) {
                    T(EMPTY, 13, k.soft, lines = 2)
                } else {
                    t.marks.take(panelRows).forEach { EventRow(it, t, k, iw - 24f, wide = true, pitch = 44) }
                }
            }
        }
    }
}

@Composable
private fun NavButtons(k: Ink, reset: Boolean, byWeek: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        NavButton(R.drawable.ic_today, "Về hôm nay", 0, k, byWeek, visible = reset)
        Spacer(GlanceModifier.width(6.dp))
        NavButton(R.drawable.ic_chevron_left, if (byWeek) "Tuần trước" else "Tháng trước", -1, k, byWeek)
        Spacer(GlanceModifier.width(6.dp))
        NavButton(R.drawable.ic_chevron_right, if (byWeek) "Tuần sau" else "Tháng sau", 1, k, byWeek)
    }
}

/** Same 30dp circle and 18dp icon as the other Purr Widgets' buttons. */
@Composable
private fun NavButton(icon: Int, label: String, step: Int, k: Ink, byWeek: Boolean, visible: Boolean = true) {
    val base = GlanceModifier.size(30.dp).cornerRadius(15.dp).background(k.box)
    val modifier = if (visible) {
        base.clickable(actionRunCallback<LunarNav>(actionParametersOf(STEP to step, BY_WEEK to byWeek)))
    } else {
        base.visibility(Visibility.Invisible)
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = label,
            colorFilter = ColorFilter.tint(k.ink),
            modifier = GlanceModifier.size(18.dp),
        )
    }
}

/** T2 … CN, Monday first; CN in red. */
@Composable
private fun Heads(k: Ink) {
    Row(GlanceModifier.fillMaxWidth().height(20.dp), verticalAlignment = Alignment.CenterVertically) {
        DayOfWeek.values().forEach { d ->
            T(
                Lunar.weekdayShort(d), 13,
                if (d == DayOfWeek.SUNDAY) k.accent else k.muted,
                FontWeight.Medium,
                modifier = GlanceModifier.defaultWeight(),
                align = TextAlign.Center,
            )
        }
    }
}

/**
 * One date. Today is filled red. Dots sit along the bottom of the date's box, up to 3: a lunar day first
 * (red for a Buddhist day, light red for Mùng 1, Rằm and each event you added), then phone events in their calendar's colour.
 * The number stays in the middle of the box whether there are dots or not. When the cell is too short
 * for dots, a lunar day turns the date red instead.
 */
@Composable
private fun DayCell(date: LocalDate?, t: Today, k: Ink, cellW: Float, cellH: Float, picked: Boolean, tap: Boolean, modifier: GlanceModifier) {
    if (date == null) {
        Box(modifier) {}
        return
    }
    val n = date.toEpochDay()
    val today = n == t.n
    val marks = t.on(n)
    val l = t.src.lunarOf(n)
    val withDot = cellH >= 30f
    val events = t.phone[n].orEmpty()
    val desc = buildString {
        append(Lunar.weekdayLong(date.dayOfWeek)).append(", ").append(Lunar.dayMonthYear(date))
        l?.let { append(", ").append(Lunar.dayName(it.day)).append(' ').append(Lunar.monthName(it)).append(" âm lịch") }
        marks.forEach { append(", ").append(it.name) }
        if (events.isNotEmpty()) append(", có sự kiện")
        if (today) append(", hôm nay") else if (picked) append(", đang xem")
    }
    var m = modifier.semantics { contentDescription = desc }
    // A tap opens a sheet with that day's lunar date, festivals and phone events.
    if (tap) m = m.clickable(actionStartActivity<LunarDayActivity>(actionParametersOf(DAY to n)))
    val boxW = minOf(cellW - 4f, 40f).coerceAtLeast(20f)
    val boxH = minOf(cellH - 4f, 42f).coerceAtLeast(18f)
    val color = when {
        today -> k.onAccent
        marks.isNotEmpty() && !withDot -> k.accent
        else -> k.ink
    }
    val bold = today || marks.any { it.major }
    // Lunar dots first, then phone events, 3 at most.
    val dots: List<ColorProvider> = if (!withDot) emptyList() else buildList {
        marks.forEach { add(if (today) k.onAccent else if (it.major) k.accent else k.dot) }
        events.forEach { c -> add(if (today) k.onAccent else ColorProvider(Color(c))) }
    }.take(PhoneCalendar.MAX_DOTS)
    val dotSize = if (boxH >= 34f) 5f else 4f
    val face: @Composable () -> Unit = {
        // The number centred in the box.
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            T(date.dayOfMonth.toString(), 15, color, if (bold) FontWeight.Bold else FontWeight.Normal, align = TextAlign.Center)
        }
        // Dots along the bottom edge, not pushing the number up.
        if (dots.isNotEmpty()) {
            Box(GlanceModifier.fillMaxSize().padding(bottom = (if (boxH >= 34f) 4f else 2f).dp), contentAlignment = Alignment.BottomCenter) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    dots.forEachIndexed { i, c ->
                        if (i > 0) Spacer(GlanceModifier.width(2.dp))
                        Box(GlanceModifier.size(dotSize.dp).cornerRadius((dotSize / 2).dp).background(c)) {}
                    }
                }
            }
        }
    }
    Box(m, contentAlignment = Alignment.Center) {
        when {
            today -> Box(GlanceModifier.size(boxW.dp, boxH.dp).cornerRadius(8.dp).background(k.accent)) { face() }
            picked -> Box(
                GlanceModifier.size(boxW.dp, boxH.dp).cornerRadius(10.dp).background(k.ink).padding(2.dp),
            ) {
                Box(GlanceModifier.fillMaxSize().cornerRadius(8.dp).background(k.ground)) { face() }
            }
            else -> Box(GlanceModifier.size(boxW.dp, boxH.dp)) { face() }
        }
    }
}

/** Row height: 44dp, or a little taller when a name needs two lines beside its date tag. */
private fun pitchFor(marks: List<LunarMark>, width: Float, wide: Boolean): Int {
    val wraps = marks.any { m -> !Lunar.fits(m.name, width - TAG_W - 8f, if (wide) 15f else 13f) }
    return if (wraps) 60 else 44
}

private const val TAG_W = 44f

@Composable
private fun Rows(marks: List<LunarMark>, t: Today, k: Ink, width: Float, wide: Boolean, pitch: Int, modifier: GlanceModifier) {
    LazyColumn(modifier) {
        // By place in the list, because one day can have several.
        items(marks.size, itemId = { it.toLong() }) { i ->
            EventRow(marks[i], t, k, width, wide, pitch)
        }
    }
}

/** "[25/12] Vía Phật A Di Đà" with the lunar date under the name. A tap shows that day. */
@Composable
private fun EventRow(m: LunarMark, t: Today, k: Ink, width: Float, wide: Boolean, pitch: Int) {
    val date = LocalDate.ofEpochDay(m.epochDay)
    val nameSp = if (wide) 15 else 13
    Column(
        GlanceModifier.fillMaxWidth().height(pitch.dp)
            .clickable(actionStartActivity<LunarDayActivity>(actionParametersOf(DAY to m.epochDay))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                GlanceModifier.width(TAG_W.dp).height(20.dp).cornerRadius(6.dp).background(if (m.major) k.accent else k.tint),
                contentAlignment = Alignment.Center,
            ) {
                T(Lunar.dayMonth(date), 12, if (m.major) k.onAccent else k.onTint, FontWeight.Medium, align = TextAlign.Center)
            }
            Spacer(GlanceModifier.width(8.dp))
            T(m.name, nameSp, if (m.major) k.accent else k.ink, FontWeight.Medium, lines = 2, modifier = GlanceModifier.defaultWeight())
        }
        Row(GlanceModifier.fillMaxWidth()) {
            Spacer(GlanceModifier.width((TAG_W + 8f).dp))
            T(Lunar.lunarShort(m.lunar), 12, k.soft)
        }
    }
}
