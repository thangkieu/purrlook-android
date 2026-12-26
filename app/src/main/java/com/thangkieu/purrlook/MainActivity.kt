package com.thangkieu.purrlook

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.ui.PurrlookApp
import com.thangkieu.purrlook.ui.PurrlookTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {
    private val tab = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tab.intValue = intent?.getIntExtra(EXTRA_TAB, 0) ?: 0
        // Read the saved theme once up front so the app doesn't open in the wrong colours for a moment.
        val firstMode = runCatching { runBlocking { Store.get(this@MainActivity).themeMode } }.getOrDefault(ThemeMode.System)
        setContent {
            val modes = remember { Store.data(this).map { it.themeMode }.distinctUntilChanged() }
            val mode by modes.collectAsState(initial = firstMode)
            val dark = mode.isDark(isSystemInDarkTheme())
            var overPhoto by remember { mutableStateOf(false) }
            LaunchedEffect(dark, overPhoto) {
                fun bar(whiteIcons: Boolean) = if (whiteIcons) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bar(dark || overPhoto), navigationBarStyle = bar(dark))
            }
            PurrlookTheme(dark) {
                PurrlookApp(tab.intValue, mode, onOverPhoto = { overPhoto = it }) { tab.intValue = it }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasExtra(EXTRA_TAB)) tab.intValue = intent.getIntExtra(EXTRA_TAB, 0)
    }

    companion object {
        const val EXTRA_TAB = "tab"
    }
}
