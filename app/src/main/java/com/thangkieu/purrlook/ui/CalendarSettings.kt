package com.thangkieu.purrlook.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.LunarCopies
import com.thangkieu.purrlook.data.LunarCalendar
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.work.LunarCalendarWorker
import kotlinx.coroutines.launch

/** Phone calendar in Settings: the switch that copies your lunar events there. Asks for access when turned on. */
@Composable
fun CalendarSettings(s: AppState) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var allowed by remember { mutableStateOf(LunarCalendar.allowed(context)) }
    var denied by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        val now = LunarCalendar.allowed(context)
        // Access given back in the phone's settings: catch up on what changed meanwhile.
        if (now && !allowed) LunarCalendarWorker.now(context)
        allowed = now
        onPauseOrDispose {}
    }
    val set: (Boolean) -> Unit = { on ->
        scope.launch {
            Store.update(context) { it.copy(lunarToCalendar = on) }
            LunarCalendarWorker.now(context)
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = LunarCalendar.allowed(context)
        denied = !allowed
        if (allowed) set(true)
    }
    CalendarCard(
        on = s.lunarToCalendar,
        allowed = allowed,
        denied = denied,
        onChange = { want -> if (want && !allowed) ask.launch(LunarCalendar.PERMISSIONS) else set(want) },
        onAllow = {
            if (activity.canAsk()) ask.launch(LunarCalendar.PERMISSIONS)
            else context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        },
    )
}

/** After a second no, Android stops asking; the app's page in the phone's settings is the only way back. */
private fun Activity?.canAsk() =
    this != null && LunarCalendar.PERMISSIONS.any { ActivityCompat.shouldShowRequestPermissionRationale(this, it) }

@Composable
internal fun CalendarCard(on: Boolean, allowed: Boolean, denied: Boolean, onChange: (Boolean) -> Unit, onAllow: () -> Unit) {
    Section("Phone calendar") {
        SwitchRow(
            "Sync lunar events",
            "Copies the events from your Lịch âm tab to a calendar named ${LunarCalendar.NAME}, for this year and the next ${LunarCopies.YEARS}",
            on, true, onChange,
        )
        if (!allowed && (on || denied)) {
            Note(
                if (on) "Calendar access is off, so the copies in your calendar no longer update. Allow it before you turn this off, or they stay there."
                else "Purr Widgets needs calendar access to add your lunar events.",
            )
            OutlinedButton(onClick = onAllow) { Text("Allow calendar access") }
        }
        Hint("The calendar stays on this phone and isn't sent to Google. Turning this off removes it.")
    }
}
