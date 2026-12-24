package com.thangkieu.purrlook.widgets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import com.thangkieu.purrlook.data.Here
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.work.Kind
import com.thangkieu.purrlook.work.Refresh
import kotlinx.coroutines.launch

/**
 * What ↻ on a Near me widget opens. It has no screen of its own: it reads where the phone is while
 * it's open (so Purr Widgets never needs location in the background), saves the spot and closes. The
 * refresh then finds the closest stops and their buses. The first time, Android asks to allow location.
 */
class NearMeActivity : ComponentActivity() {
    private val kind get() = if (intent?.getStringExtra(NearMeService.EXTRA_KIND) == Kind.Weather.key) Kind.Weather else Kind.Buses

    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) locate() else stop("Location is off for Purr Widgets. Tap ↻ to allow it.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        skipTransition(opening = true)
        skipTransition(opening = false)
        super.onCreate(savedInstanceState)
        seeThroughBars()
        if (savedInstanceState != null) return
        if (Here.allowed(this)) locate() else ask.launch(Here.permissions)
    }

    private fun locate() {
        lifecycleScope.launch {
            note(if (kind == Kind.Weather) "Finding your area…" else "Finding stops near you…")
            val here = Here.now(this@NearMeActivity)
            if (here == null) {
                stop("Couldn't get your location. Is location on?")
                return@launch
            }
            Store.update(this@NearMeActivity) {
                it.copy(nearLat = here.latitude, nearLon = here.longitude, nearAt = System.currentTimeMillis(), weatherNote = null)
            }
            Refresh.now(applicationContext, kind)
            finish()
        }
    }

    private suspend fun note(text: String?) {
        if (kind == Kind.Weather) {
            Store.update(this) { it.copy(weatherNote = text) }
            runCatching { WeatherWidget().updateAll(this) }
        } else {
            Store.update(this) { it.copy(nearNote = text) }
            runCatching { TransitWidget().updateAll(this) }
        }
    }

    private fun stop(text: String) {
        lifecycleScope.launch {
            note(text)
            finish()
        }
    }

    override fun finish() {
        super.finish()
        if (android.os.Build.VERSION.SDK_INT < 34) skipTransition(opening = false)
    }
}
