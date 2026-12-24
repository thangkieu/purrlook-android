package com.thangkieu.purrlook.widgets

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.glance.appwidget.updateAll
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.data.Here
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.work.Kind
import com.thangkieu.purrlook.work.Refresh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * What ↻ on a Near me widget runs once location is allowed. It opens no screen, so nothing flashes:
 * Android lets a service that a widget tap starts read location as if Purr Widgets were open. It reads the
 * spot, saves it, starts the refresh and stops, usually within a few seconds. Purr Widgets still never
 * reads location in the background on its own. The first time, [NearMeActivity] asks to allow location.
 */
class NearMeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var running = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val allowed = Here.allowed(this)
        // Buses unless a weather widget's ↻ started this.
        val kind = if (intent?.getStringExtra(EXTRA_KIND) == Kind.Weather.key) Kind.Weather else Kind.Buses
        goForeground(allowed)
        if (running) return START_NOT_STICKY
        running = true
        scope.launch {
            if (!allowed) {
                note(kind, "Location is off for Purr Widgets. Tap ↻ to allow it.")
            } else {
                note(kind, if (kind == Kind.Weather) "Finding your area…" else "Finding stops near you…")
                runCatching { Refresh.busy(applicationContext, kind) }
                val here = runCatching { Here.now(this@NearMeService) }.getOrNull()
                if (here == null) {
                    runCatching { Refresh.done(applicationContext, kind) }
                    note(kind, "Couldn't get your location. Is location on?")
                } else {
                    Store.update(this@NearMeService) {
                        it.copy(nearLat = here.latitude, nearLon = here.longitude, nearAt = System.currentTimeMillis(), weatherNote = null)
                    }
                    Refresh.now(applicationContext, kind)
                }
            }
            ServiceCompat.stopForeground(this@NearMeService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** Android needs a notice while the service runs. It shows only for the few seconds this takes. */
    private fun goForeground(allowed: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Near me", NotificationManager.IMPORTANCE_MIN))
        }
        val notice = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_bus)
            .setContentTitle("Finding where you are")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .build()
        // Without location allowed, a location service can't start on newer Android, so it runs as a short task instead.
        val type = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> 0
            allowed -> ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            Build.VERSION.SDK_INT >= 34 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
            else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        }
        runCatching { ServiceCompat.startForeground(this, ID, notice, type) }
    }

    private suspend fun note(kind: Kind, text: String?) {
        if (kind == Kind.Weather) {
            Store.update(this) { it.copy(weatherNote = text) }
            runCatching { WeatherWidget().updateAll(this) }
        } else {
            Store.update(this) { it.copy(nearNote = text) }
            runCatching { TransitWidget().updateAll(this) }
        }
    }

    companion object {
        /** "weather" when a weather widget's ↻ asked for the spot. */
        const val EXTRA_KIND = "kind"
        private const val CHANNEL = "near_me"
        private const val ID = 41
    }
}
