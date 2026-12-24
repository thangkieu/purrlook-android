package com.thangkieu.purrlook.widgets

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.data.PhoneCalendar
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.ui.PurrlookTheme
import com.thangkieu.purrlook.work.CalendarWatch
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Settings for the Lịch âm widget: show events from the phone's calendars, and which calendars.
 * Opens when you hold the widget and choose its settings. It only reads the calendar.
 */
class LunarSetupActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Placing the widget works even if you leave this screen without saving.
        setResult(Activity.RESULT_OK, resultIntent())
        val state = runCatching { runBlocking { Store.get(this@LunarSetupActivity) } }.getOrDefault(AppState())
        setContent {
            PurrlookTheme(state.themeMode.isDark(isSystemInDarkTheme())) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Setup(state) { on, hidden -> save(on, hidden) }
                }
            }
        }
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private fun save(on: Boolean, hidden: List<Long>) {
        val context = this
        lifecycleScope.launch {
            Store.update(context) { it.copy(phoneEvents = on, hiddenCalendars = hidden) }
            PhoneCalendar.forget()
            runCatching { CalendarWatch.schedule(context) }
            runCatching {
                if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    LunarWidget().update(context, GlanceAppWidgetManager(context).getGlanceIdBy(widgetId))
                } else {
                    LunarWidget().updateAll(context)
                }
            }
            setResult(Activity.RESULT_OK, resultIntent())
            finish()
        }
    }
}

@Composable
private fun Setup(state: AppState, onSave: (Boolean, List<Long>) -> Unit) {
    val context = LocalContext.current
    val activity = context as Activity
    var allowed by remember { mutableStateOf(PhoneCalendar.allowed(context)) }
    var on by remember { mutableStateOf(state.phoneEvents && allowed) }
    var denied by remember { mutableStateOf(false) }
    var calendars by remember { mutableStateOf(if (allowed) PhoneCalendar.calendars(context) else emptyList()) }
    val hidden = remember { mutableStateListOf<Long>().apply { addAll(state.hiddenCalendars) } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        on = granted
        denied = !granted
        if (granted) calendars = PhoneCalendar.calendars(context)
    }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Lịch âm", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Phone calendar events", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Dots under the date in each calendar's colour, and a list in the day sheet. Purr Widgets only reads your calendar; it never changes events.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = on,
                        onCheckedChange = { want ->
                            if (!want) on = false
                            else if (allowed) on = true
                            else ask.launch(Manifest.permission.READ_CALENDAR)
                        },
                    )
                }
                if (denied && !allowed) {
                    Text("Calendar access is off for Purr Widgets.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    // After a second no, Android stops asking; the app's settings page is the only way back.
                    val canAsk = ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_CALENDAR)
                    FilledTonalButton(onClick = {
                        if (canAsk) {
                            ask.launch(Manifest.permission.READ_CALENDAR)
                        } else {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                        }
                    }) { Text(if (canAsk) "Allow calendar access" else "Open Purr Widgets' settings") }
                }
            }
        }
        if (on && calendars.isNotEmpty()) {
            Text("Calendars", style = MaterialTheme.typography.titleSmall)
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    calendars.forEach { cal ->
                        val shown = cal.id !in hidden
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { if (shown) hidden += cal.id else hidden -= cal.id }.padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Checkbox(checked = shown, onCheckedChange = { if (it) hidden -= cal.id else hidden += cal.id })
                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(cal.color)))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(cal.name.ifBlank { "Calendar" }, style = MaterialTheme.typography.bodyLarge)
                                if (cal.account.isNotBlank() && cal.account != cal.name) {
                                    Text(cal.account, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        } else if (on) {
            Text("No calendars on this phone yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(onClick = { onSave(on, hidden.toList()) }, modifier = Modifier.fillMaxWidth()) { Text("Done") }
    }
}
