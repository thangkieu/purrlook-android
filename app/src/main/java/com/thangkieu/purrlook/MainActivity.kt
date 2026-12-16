package com.thangkieu.purrlook

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableIntStateOf
import com.thangkieu.purrlook.ui.PurrlookApp
import com.thangkieu.purrlook.ui.PurrlookTheme

class MainActivity : ComponentActivity() {
    private val tab = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tab.intValue = intent?.getIntExtra(EXTRA_TAB, 0) ?: 0
        setContent {
            PurrlookTheme {
                PurrlookApp(tab.intValue) { tab.intValue = it }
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
