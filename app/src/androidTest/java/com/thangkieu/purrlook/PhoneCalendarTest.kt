package com.thangkieu.purrlook

import android.Manifest
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.purrlook.data.PhoneCalendar
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** The calendar queries run on a real phone's calendar store: right columns, right filters. */
class PhoneCalendarTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext

    @Before
    fun allow() {
        inst.uiAutomation.grantRuntimePermission(ctx.packageName, Manifest.permission.READ_CALENDAR)
    }

    @Test
    fun queriesRun() {
        assertTrue(PhoneCalendar.allowed(ctx))
        val cals = PhoneCalendar.calendarsOrThrow(ctx)
        val today = LocalDate.now().toEpochDay()
        val events = PhoneCalendar.eventsOrThrow(ctx, today - 40, today + 40, listOf(1L, 2L))
        android.util.Log.i("PhoneCalendarTest", "calendars=${cals.size} events=${events.size}")
    }
}
