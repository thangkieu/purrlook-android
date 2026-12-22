package com.thangkieu.purrlook

import android.app.Application
import com.thangkieu.purrlook.work.Refresh

class PurrlookApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Refresh.schedule(this)
        com.thangkieu.purrlook.widgets.PetTick.schedule(this)
        com.thangkieu.purrlook.work.Reminders.scheduleSoon(this)
    }
}
