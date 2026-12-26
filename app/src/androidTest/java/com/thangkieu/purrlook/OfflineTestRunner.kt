package com.thangkieu.purrlook

import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner
import com.thangkieu.purrlook.work.Refresh

/**
 * Turns live refreshes off before the app starts. Placing a widget fetches prices, buses or weather, and an
 * emulator with a connection could swap a test's sample data for the real thing halfway through.
 */
class OfflineTestRunner : AndroidJUnitRunner() {
    override fun onCreate(arguments: Bundle?) {
        Refresh.live = false
        super.onCreate(arguments)
    }
}
