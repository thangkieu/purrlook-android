package com.thangkieu.purrlook.lock

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.Tint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** A one-tap lock button. The tap opens LockActivity, which locks at once, or shows setup if the lock is off. */
class LockWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val state = Store.get(context)
                appWidgetIds.forEach { manager.updateAppWidget(it, views(context, state)) }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun updateAll(context: Context, state: AppState) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, LockWidgetProvider::class.java))
            ids.forEach { manager.updateAppWidget(it, views(context, state)) }
        }

        private fun views(context: Context, state: AppState): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_lock)
            val tap = Intent(context, LockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            v.setOnClickPendingIntent(
                R.id.lock,
                PendingIntent.getActivity(context, 0, tap, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            Tint(context, state.themeMode).chip(v, R.id.lock)
            return v
        }
    }
}
