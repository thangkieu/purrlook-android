package com.thangkieu.purrlook

import android.app.Application
import androidx.work.WorkManager
import com.thangkieu.purrlook.work.LunarCalendarWorker
import com.thangkieu.purrlook.work.Refresh

class PurrlookApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Refresh.schedule(this)
        // The pet widget moved to Purr Pet. Phones that had it still have its half-hourly redraw scheduled.
        WorkManager.getInstance(this).cancelUniqueWork("pets")
        LunarCalendarWorker.schedule(this)
        com.thangkieu.purrlook.work.Reminders.scheduleSoon(this)
    }
}
