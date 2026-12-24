package com.thangkieu.purrlook.lock

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Lets the Lock widget lock the screen. It asks Android for one power only, "lock the screen"
 * (force-lock), and you switch it on yourself. Android then asks for your PIN, pattern or password
 * on the next unlock after a widget lock, not fingerprint or face.
 */
class LockAdmin : DeviceAdminReceiver() {
    companion object {
        fun component(context: Context) = ComponentName(context, LockAdmin::class.java)

        private fun dpm(context: Context) = context.getSystemService(DevicePolicyManager::class.java)

        fun isOn(context: Context): Boolean = dpm(context)?.isAdminActive(component(context)) == true

        /** Locks now. False when the lock isn't switched on, so the caller can show the setup guide. */
        fun lock(context: Context): Boolean {
            if (!isOn(context)) return false
            return runCatching { dpm(context)!!.lockNow(); true }.getOrDefault(false)
        }

        /** Switches the lock off. Android won't let you uninstall Purr Widgets while it's on. */
        fun switchOff(context: Context) {
            runCatching { dpm(context)?.removeActiveAdmin(component(context)) }
        }

        fun switchOnIntent(context: Context, why: String): Intent =
            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(context))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, why)
    }
}
