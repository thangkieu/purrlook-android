package com.thangkieu.purrlook.core

/** Reads Android's list of switched-on accessibility services (Settings.Secure, colon-separated). */
object Access {
    /** True when [component] ("package/class", short or full class) is in [setting]. */
    fun isOn(setting: String?, packageName: String, className: String): Boolean {
        if (setting.isNullOrBlank()) return false
        val short = className.removePrefix(packageName)
        return setting.split(':').map { it.trim() }.any { entry ->
            val pkg = entry.substringBefore('/', "")
            val cls = entry.substringAfter('/', "")
            pkg.equals(packageName, ignoreCase = true) &&
                (cls.equals(className, ignoreCase = true) || cls.equals(short, ignoreCase = true))
        }
    }
}
