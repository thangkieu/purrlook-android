package com.thangkieu.purrlook.lock

import android.content.Context
import android.content.Intent
import android.net.Uri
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
 * What the Lock widget opens. If the lock is switched on it locks straight away and closes, with
 * no screen of its own. Otherwise it shows the steps to switch the lock on.
 */
class LockActivity : ComponentActivity() {
    private var on by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val guide = intent?.getBooleanExtra(EXTRA_GUIDE, false) == true
        if (!guide && LockAdmin.lock(this)) {
            finish()
            return
        }
        val mode = runCatching { runBlocking { Store.get(this@LockActivity).themeMode } }.getOrDefault(ThemeMode.System)
        setContent {
            PurrlookTheme(mode.isDark(isSystemInDarkTheme())) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Guide(on = on, onClose = { finish() })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        on = LockAdmin.isOn(this)
    }

    @Composable
    private fun Guide(on: Boolean, onClose: () -> Unit) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Lock screen widget", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            Section {
                Overline(if (on) "On" else "Off")
                Text(
                    if (on) "Ready. Tap the Lock widget to lock your screen."
                    else "Off. Switch it on once below, then the widget locks your screen with one tap.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Hint("After a widget lock, Android asks for your PIN, pattern or password the next time you unlock, not your fingerprint or face. The power button works as usual.")
            }
            if (!on) {
                Step(1, "Switch on Purr Widgets lock", "Android shows what Purr Widgets asks for: only to lock the screen. Tap Activate.", "Switch on") {
                    startActivity(LockAdmin.switchOnIntent(this@LockActivity, "Lets the Lock widget lock your screen. Purr Widgets can do nothing else with this."))
                }
                Step(2, "Only if Android blocks step 1", "If Android says it's a restricted setting, open App info, tap the ⋮ menu at the top right, choose Allow restricted settings, then do step 1 again.", "Open App info") {
                    openAppInfo(this@LockActivity)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (on) {
                    Button(onClick = { if (LockAdmin.lock(this@LockActivity)) finish() }) { Text("Lock now to try it") }
                    TextButton(onClick = { LockAdmin.switchOff(this@LockActivity); this@LockActivity.on = false }) { Text("Switch off") }
                }
                TextButton(onClick = onClose) { Text("Close") }
            }
            if (on) {
                Hint("Switch the lock off here before you uninstall Purr Widgets; Android won't uninstall it while the lock is on.", Modifier.padding(horizontal = 20.dp))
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
