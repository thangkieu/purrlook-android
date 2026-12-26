package com.thangkieu.purrlook.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reads events already on the phone, from any calendar app that syncs to it. Read only: nothing here
 * adds, changes or sends events. Leaves out our own copies of your lunar events ([LunarCalendar]), which Lịch âm
 * already shows.
 */
object PhoneCalendar {
    data class Cal(val id: Long, val name: String, val account: String, val color: Int)

    data class Event(
        val id: Long,
        val title: String,
        val begin: Long,
        val end: Long,
        val allDay: Boolean,
        val calendarId: Long,
        val calendar: String,
        val color: Int,
        /** First and last day it covers, as days since 1970 in the phone's time zone. */
        val firstDay: Long,
        val lastDay: Long,
    )

    /** Julian day number of 1970-01-01, to turn the calendar's day numbers into days since 1970. */
    private const val JULIAN_EPOCH = 2_440_588L

    /** The most dots a date shows. */
    const val MAX_DOTS = 3

    fun allowed(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Calendars on the phone that are switched on in the phone's calendar app. */
    fun calendars(context: Context): List<Cal> =
        if (!allowed(context)) emptyList() else runCatching { calendarsOrThrow(context) }.getOrDefault(emptyList())

    /** [calendars] without the safety net, so a test can tell a broken query from an empty calendar. */
    internal fun calendarsOrThrow(context: Context): List<Cal> {
        val out = mutableListOf<Cal>()
        val own = LunarCalendar.ids(context)
        run {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                arrayOf(
                    CalendarContract.Calendars._ID,
                    CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Calendars.ACCOUNT_NAME,
                    CalendarContract.Calendars.CALENDAR_COLOR,
                ),
                "${CalendarContract.Calendars.VISIBLE} = 1",
                null,
                "${CalendarContract.Calendars.ACCOUNT_NAME} ASC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    if (c.getLong(0) !in own) out += Cal(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getInt(3))
                }
            }
        }
        return out
    }

    /** Events on the days [fromDay]..[toDay], soonest first, leaving out [hidden] calendars and ones you declined. */
    fun events(context: Context, fromDay: Long, toDay: Long, hidden: Collection<Long>): List<Event> =
        if (!allowed(context)) emptyList() else runCatching { eventsOrThrow(context, fromDay, toDay, hidden) }.getOrDefault(emptyList())

    /** [events] without the safety net, so a test can tell a broken query from an empty calendar. */
    internal fun eventsOrThrow(context: Context, fromDay: Long, toDay: Long, hidden: Collection<Long>): List<Event> {
        val zone = ZoneId.systemDefault()
        // A day either side: all-day events are kept in UTC, so they can start "yesterday" in local time.
        val begin = LocalDate.ofEpochDay(fromDay - 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = LocalDate.ofEpochDay(toDay + 2).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, begin)
            ContentUris.appendId(it, end)
        }.build()
        val skip = hidden + LunarCalendar.ids(context)
        val where = buildString {
            append("${CalendarContract.Instances.VISIBLE} = 1")
            append(" AND (${CalendarContract.Instances.SELF_ATTENDEE_STATUS} IS NULL")
            append(" OR ${CalendarContract.Instances.SELF_ATTENDEE_STATUS} != ${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED})")
            if (skip.isNotEmpty()) append(" AND ${CalendarContract.Instances.CALENDAR_ID} NOT IN (${skip.joinToString(",")})")
        }
        val out = mutableListOf<Event>()
        run {
            context.contentResolver.query(
                uri,
                arrayOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                    CalendarContract.Instances.CALENDAR_ID,
                    CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Instances.DISPLAY_COLOR,
                    CalendarContract.Instances.START_DAY,
                    CalendarContract.Instances.END_DAY,
                ),
                where,
                null,
                "${CalendarContract.Instances.ALL_DAY} DESC, ${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val first = c.getLong(8) - JULIAN_EPOCH
                    val last = maxOf(first, c.getLong(9) - JULIAN_EPOCH)
                    if (last < fromDay || first > toDay) continue
                    out += Event(
                        id = c.getLong(0),
                        title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "(Không có tiêu đề)",
                        begin = c.getLong(2),
                        end = c.getLong(3),
                        allDay = c.getInt(4) == 1,
                        calendarId = c.getLong(5),
                        calendar = c.getString(6).orEmpty(),
                        color = c.getInt(7),
                        firstDay = first,
                        lastDay = last,
                    )
                }
            }
        }
        return out
    }

    /** One colour per event on each day it covers, at most [MAX_DOTS] a day, in the events' order. */
    fun dots(events: List<Event>, fromDay: Long, toDay: Long): Map<Long, List<Int>> {
        val out = HashMap<Long, MutableList<Int>>()
        for (e in events) {
            for (d in maxOf(e.firstDay, fromDay)..minOf(e.lastDay, toDay)) {
                val list = out.getOrPut(d) { mutableListOf() }
                if (list.size < MAX_DOTS) list += e.color
            }
        }
        return out
    }

    private data class Key(val from: Long, val to: Long, val hidden: List<Long>)

    @Volatile private var cached: Pair<Key, Map<Long, List<Int>>>? = null
    @Volatile private var cachedAt = 0L

    /** [dots] for a range, kept for a while so the widget can redraw often without asking the calendar each time. */
    fun dotsCached(context: Context, fromDay: Long, toDay: Long, hidden: List<Long>): Map<Long, List<Int>> {
        val key = Key(fromDay, toDay, hidden.sorted())
        val hit = cached
        if (hit != null && hit.first == key && System.currentTimeMillis() - cachedAt < 15 * 60_000L) return hit.second
        val map = dots(events(context, fromDay, toDay, hidden), fromDay, toDay)
        cached = key to map
        cachedAt = System.currentTimeMillis()
        return map
    }

    /** The phone's calendar changed: read it again next time. */
    fun forget() {
        cached = null
    }

    /** Opens one event in the phone's calendar app. */
    fun openIntent(e: Event) =
        android.content.Intent(android.content.Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)
}
