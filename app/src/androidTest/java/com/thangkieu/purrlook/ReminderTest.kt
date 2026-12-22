package com.thangkieu.purrlook

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.os.Build
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.purrlook.core.ChaySet
import com.thangkieu.purrlook.core.LunarEvent
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.work.Reminders
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** The Lịch âm reminders on a real phone: the alarm is set, and a due reminder shows a notification. */
class ReminderTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext

    @After
    fun tearDown() = runBlocking {
        Store.update(ctx) { it.copy(chaySet = ChaySet.Off, lunarEvents = emptyList()) }
        Reminders.schedule(ctx)
        ctx.getSystemService(NotificationManager::class.java).cancelAll()
    }

    @Test
    fun anAlarmIsSetForTheNextReminderAndClearedWhenOff() = runBlocking {
        Store.update(ctx) { it.copy(chaySet = ChaySet.Thap, chayEve = true, chayDay = true) }
        Reminders.schedule(ctx)
        val alarms = ctx.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        Log.i(TAG, "exact alarms allowed: $exact")
        assertTrue("exact alarms are allowed", exact)
        assertNotNull("an alarm is set", Reminders.pending(ctx, 0L, PendingIntent.FLAG_NO_CREATE))

        Store.update(ctx) { it.copy(chaySet = ChaySet.Off) }
        Reminders.schedule(ctx)
        assertNull("no alarm with nothing to remind", Reminders.pending(ctx, 0L, PendingIntent.FLAG_NO_CREATE))
    }

    @Test
    fun aDueReminderShowsANotification() = runBlocking {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            inst.uiAutomation.grantRuntimePermission(ctx.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        // A monthly event on the lunar day of yesterday, so its 8 AM reminder of yesterday is in the past.
        val st = Store.update(ctx) { it.copy(chaySet = ChaySet.Off, lunarEvents = listOf(LunarEvent("t", "Cúng thử", day = 1, repeat = com.thangkieu.purrlook.core.Repeat.Monthly))) }
        val past = Reminders.all(st, LocalDateTime.now().minusDays(35)).first { it.at.isBefore(LocalDateTime.now()) }
        Reminders.fire(ctx, past.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
        val manager = ctx.getSystemService(NotificationManager::class.java)
        var titles = emptyList<String>()
        val end = System.currentTimeMillis() + 5000
        while (System.currentTimeMillis() < end) {
            titles = manager.activeNotifications.mapNotNull { it.notification.extras.getCharSequence("android.title")?.toString() }
            if (titles.isNotEmpty()) break
            Thread.sleep(100)
        }
        Log.i(TAG, "notifications: $titles")
        assertTrue("the reminder shows: $titles", titles.any { it.endsWith("Cúng thử") })
    }

    companion object {
        private const val TAG = "ReminderTest"
    }
}
