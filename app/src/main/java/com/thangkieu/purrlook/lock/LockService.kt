package com.thangkieu.purrlook.lock

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.thangkieu.purrlook.core.Access

/**
 * Locks the screen when you tap the Lock widget, the same way the power button does, so fingerprint
 * and face unlock keep working. It listens to no events and reads nothing on screen.
 */
class LockService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (running === this) running = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (running === this) running = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    companion object {
        @Volatile private var running: LockService? = null

        /** Locks now. False when the service isn't running, so the caller can show the setup guide. */
        fun lock(): Boolean = running?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true

        val isRunning: Boolean get() = running != null

        /** Whether you've switched Purrlook's lock on under Accessibility (it may still have been stopped). */
        fun isSwitchedOn(context: Context): Boolean = Access.isOn(
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
            context.packageName,
            LockService::class.java.name,
        )
    }
}
