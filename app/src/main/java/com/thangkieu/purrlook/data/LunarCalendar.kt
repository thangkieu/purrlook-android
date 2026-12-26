package com.thangkieu.purrlook.data

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import androidx.core.content.ContextCompat
import com.thangkieu.purrlook.core.LunarCopies
import com.thangkieu.purrlook.core.LunarCopy
import com.thangkieu.purrlook.widgets.PhoneLunar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Copies the lunar events you added into a calendar of their own on this phone, "Lunar events", while the
 * switch in Settings is on. It only ever writes to that calendar. The calendar belongs to no online account,
 * so it stays on the phone, and other apps see it as read only because a change there would be overwritten.
 */
object LunarCalendar {
    const val NAME = "Lunar events"
    private const val ACCOUNT = "Purr Widgets"
    private const val COLOR = 0xFFA9432A.toInt()
    private const val DAY_MS = 86_400_000L

    /** The calendar store refuses more than 500 changes at once. */
    private const val BATCH = 200

    private const val OURS = "${Calendars.ACCOUNT_NAME} = ? AND ${Calendars.ACCOUNT_TYPE} = ?"
    private val oursArgs = arrayOf(ACCOUNT, CalendarContract.ACCOUNT_TYPE_LOCAL)

    val PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

    fun allowed(context: Context) =
        PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    private val lock = Mutex()

    /** Makes the phone's calendar match your events, or takes the calendar away when the switch is off. */
    suspend fun sync(context: Context) {
        if (!allowed(context)) return
        // One at a time, and the state is read inside, so the last run always leaves the newest events.
        lock.withLock {
            withContext(Dispatchers.IO) {
                val state = Store.get(context)
                if (state.lunarToCalendar) write(context, LunarCopies.of(PhoneLunar, state.lunarEvents, LocalDate.now()))
                else remove(context)
            }
        }
    }

    /** The row ids of our calendar: one, or none. Needs only permission to read. */
    internal fun ids(context: Context): List<Long> {
        val out = mutableListOf<Long>()
        context.contentResolver.query(Calendars.CONTENT_URI, arrayOf(Calendars._ID), OURS, oursArgs, "${Calendars._ID} ASC")
            ?.use { c -> while (c.moveToNext()) out += c.getLong(0) }
        return out
    }

    /** What the calendar holds now, by row id. */
    internal fun copies(context: Context, calendar: Long): List<Pair<Long, LunarCopy>> {
        val out = mutableListOf<Pair<Long, LunarCopy>>()
        context.contentResolver.query(
            Events.CONTENT_URI,
            arrayOf(Events._ID, Events.DTSTART, Events.TITLE, Events.DESCRIPTION),
            "${Events.CALENDAR_ID} = ? AND ${Events.DELETED} = 0",
            arrayOf(calendar.toString()),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                out += c.getLong(0) to LunarCopy(Math.floorDiv(c.getLong(1), DAY_MS), c.getString(2).orEmpty(), c.getString(3).orEmpty())
            }
        }
        return out
    }

    private fun write(context: Context, wanted: List<LunarCopy>) {
        val calendar = ids(context).firstOrNull() ?: create(context)
        val changes = LunarCopies.changes(copies(context, calendar), wanted)
        val events = asOwner(Events.CONTENT_URI)
        val work = changes.remove.map { ContentProviderOperation.newDelete(ContentUris.withAppendedId(events, it)).build() } +
            changes.add.map { ContentProviderOperation.newInsert(events).withValues(row(calendar, it)).build() }
        work.chunked(BATCH).forEach { context.contentResolver.applyBatch(CalendarContract.AUTHORITY, ArrayList(it)) }
    }

    private fun create(context: Context): Long {
        val values = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, ACCOUNT)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.OWNER_ACCOUNT, ACCOUNT)
            put(Calendars.NAME, NAME)
            put(Calendars.CALENDAR_DISPLAY_NAME, NAME)
            put(Calendars.CALENDAR_COLOR, COLOR)
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_READ)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
        }
        val uri = checkNotNull(context.contentResolver.insert(asOwner(Calendars.CONTENT_URI), values)) { "The phone didn't add the calendar" }
        return ContentUris.parseId(uri)
    }

    private fun row(calendar: Long, copy: LunarCopy) = ContentValues().apply {
        put(Events.CALENDAR_ID, calendar)
        put(Events.TITLE, copy.title)
        put(Events.DESCRIPTION, copy.about)
        // All-day events are kept from midnight to midnight in UTC, whatever the phone's time zone.
        put(Events.DTSTART, copy.epochDay * DAY_MS)
        put(Events.DTEND, (copy.epochDay + 1) * DAY_MS)
        put(Events.ALL_DAY, 1)
        put(Events.EVENT_TIMEZONE, "UTC")
        put(Events.AVAILABILITY, Events.AVAILABILITY_FREE)
    }

    /** Taking the calendar away takes its events with it. */
    private fun remove(context: Context) {
        ids(context).forEach { context.contentResolver.delete(ContentUris.withAppendedId(asOwner(Calendars.CONTENT_URI), it), null, null) }
    }

    /** Only a calendar's owner may add or remove it, or write to one that is read only for other apps. */
    private fun asOwner(uri: Uri): Uri = uri.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, ACCOUNT)
        .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
        .build()
}
