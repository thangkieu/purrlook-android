package com.thangkieu.purrlook

import android.provider.CalendarContract.Calendars
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.purrlook.core.LunarCopies
import com.thangkieu.purrlook.core.LunarEvent
import com.thangkieu.purrlook.core.Repeat
import com.thangkieu.purrlook.data.LunarCalendar
import com.thangkieu.purrlook.data.PhoneCalendar
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.PhoneLunar
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** Your lunar events in a real phone's calendar store: added, changed, removed, and gone with the switch off. */
class LunarCalendarTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val today = LocalDate.now()
    private val gio = LunarEvent("g", "Giỗ thử", day = 12, month = 3)

    @Before
    fun allow() = LunarCalendar.PERMISSIONS.forEach { inst.uiAutomation.grantRuntimePermission(ctx.packageName, it) }

    @After
    fun tearDown() = set(false)

    private fun set(on: Boolean, vararg events: LunarEvent) = runBlocking {
        Store.update(ctx) { it.copy(lunarToCalendar = on, lunarEvents = events.toList()) }
        LunarCalendar.sync(ctx)
    }

    private fun rows() = LunarCalendar.copies(ctx, LunarCalendar.ids(ctx).single())

    @Test
    fun theCalendarFollowsYourEvents() {
        set(true, gio)
        val first = rows()
        assertEquals(LunarCopies.YEARS + 2, first.size)
        assertEquals(LunarCopies.of(PhoneLunar, listOf(gio), today).toSet(), first.map { it.second }.toSet())
        ctx.contentResolver.query(Calendars.CONTENT_URI, arrayOf(Calendars.CALENDAR_DISPLAY_NAME, Calendars.VISIBLE), "${Calendars._ID} = ${LunarCalendar.ids(ctx).single()}", null, null)!!.use {
            assertTrue(it.moveToFirst())
            assertEquals("Lunar events" to 1, it.getString(0) to it.getInt(1))
        }

        // Nothing changed: the same rows stay.
        set(true, gio)
        assertEquals(first.toSet(), rows().toSet())

        // A second event is added beside them; more rows than one batch holds.
        val monthly = List(3) { LunarEvent("m$it", "Cúng rằm $it", day = 15, repeat = Repeat.Monthly) }
        set(true, gio, *monthly.toTypedArray())
        assertTrue(rows().containsAll(first))
        assertEquals(LunarCopies.of(PhoneLunar, listOf(gio) + monthly, today).size, rows().size)

        // Renamed, then deleted.
        set(true, gio.copy(name = "Giỗ khác"))
        assertEquals(setOf("Giỗ khác"), rows().map { it.second.title }.toSet())
        set(true)
        assertEquals(0, rows().size)

        // Off: the calendar goes.
        set(true, gio)
        set(false, gio)
        assertEquals(emptyList<Long>(), LunarCalendar.ids(ctx))
    }

    @Test
    fun theWidgetDoesNotShowTheCopiesAgain() {
        set(true, LunarEvent("m", "Cúng thử", day = 15, repeat = Repeat.Monthly))
        val day = today.toEpochDay()
        assertTrue(rows().any { it.second.epochDay in day..day + 40 })
        assertTrue(PhoneCalendar.eventsOrThrow(ctx, day, day + 40, emptyList()).none { it.title == "Cúng thử" })
        assertTrue(PhoneCalendar.calendarsOrThrow(ctx).none { it.name == LunarCalendar.NAME })
    }
}
