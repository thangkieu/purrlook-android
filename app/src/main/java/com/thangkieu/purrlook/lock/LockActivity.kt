package com.thangkieu.purrlook.lock

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.ui.Hint
import com.thangkieu.purrlook.ui.Overline
import com.thangkieu.purrlook.ui.PurrlookTheme
import com.thangkieu.purrlook.ui.Section
import kotlinx.coroutines.runBlocking

/**
 * What the Lock widget opens. If the lock service is running it locks straight away and closes, with
 * no screen of its own. Otherwise it shows the steps to switch the lock on.
 */
class LockActivity : ComponentActivity() {
    private var on by mutableStateOf(false)
    private var stopped by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val guide = intent?.getBooleanExtra(EXTRA_GUIDE, false) == true
        if (!guide && LockService.lock()) {
            finish()
            return
        }
        val mode = runCatching { runBlocking { Store.get(this@LockActivity).themeMode } }.getOrDefault(ThemeMode.System)
        setContent {
            PurrlookTheme(mode.isDark(isSystemInDarkTheme())) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Guide(on = on, stopped = stopped, onClose = { finish() })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        on = LockService.isSwitchedOn(this)
        stopped = on && !LockService.isRunning
    }

    @Composable
    private fun Guide(on: Boolean, stopped: Boolean, onClose: () -> Unit) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Lock screen widget", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            Section {
                val status = when {
                    stopped -> "Switched on, but Android has stopped it. Switch it off and on again in step 2, then check step 3."
                    on -> "Ready. Tap the Lock widget to lock your screen. Fingerprint and face unlock still work."
                    else -> "Off. Follow the steps below once, then the widget locks your screen with one tap."
                }
                Overline(if (on && !stopped) "On" else if (stopped) "Stopped" else "Off")
                Text(status, style = MaterialTheme.typography.bodyLarge)
            }
            Step(1, "Allow restricted settings", buildString {
                append("Android 13 and later blocks accessibility for apps installed from an APK until you allow it. ")
                append("Try step 2 first. If Android says it's a restricted setting, come back here, open App info, tap the ⋮ menu at the top right and choose Allow restricted settings, then do step 2 again.")
            }, "Open App info", visible = Build.VERSION.SDK_INT >= 33) { openAppInfo(this@LockActivity) }
            Step(2, "Switch on Purrlook lock", "In Accessibility, open Installed apps (or Downloaded apps), tap Purrlook lock and switch it on. Android warns that it can see your screen; Purrlook's lock listens to nothing and only presses lock when you tap the widget.", "Open Accessibility") {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            Step(3, "Keep it from being stopped", "Some phones' battery savers stop accessibility services, mainly Xiaomi, Oppo and sometimes Samsung. In App info, open Battery and choose Unrestricted.", "Open App info") {
                openAppInfo(this@LockActivity)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (on && !stopped) {
                    Button(onClick = { if (LockService.lock()) finish() }) { Text("Lock now to try it") }
                }
                TextButton(onClick = onClose) { Text("Close") }
            }
        }
    }

    @Composable
    private fun Step(n: Int, title: String, text: String, action: String, visible: Boolean = true, onAction: () -> Unit) {
        if (!visible) return
        Section {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp)) {
                    Text("$n", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 5.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp))
            }
            Hint(text)
            FilledTonalButton(onClick = onAction) { Text(action) }
        }
    }

    companion object {
        const val EXTRA_GUIDE = "guide"

        fun guide(context: Context) =
            Intent(context, LockActivity::class.java).putExtra(EXTRA_GUIDE, true)

        fun openAppInfo(context: Context) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
