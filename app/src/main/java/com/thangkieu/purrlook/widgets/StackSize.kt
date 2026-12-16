package com.thangkieu.purrlook.widgets

import android.appwidget.AppWidgetManager
import android.os.Build
import android.util.TypedValue
import android.widget.RemoteViews
import com.thangkieu.purrlook.core.StackFit

/** Makes a StackView's front card fill the whole widget (Android 12 and later). See [StackFit]. */
object StackSize {
    fun fill(manager: AppWidgetManager, widgetId: Int, views: RemoteViews, stackId: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val options = manager.getAppWidgetOptions(widgetId)
        // Portrait size: the narrowest width and the tallest height.
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        if (width <= 0 || height <= 0) return
        val m = StackFit.margins(width.toFloat(), height.toFloat())
        val dp = TypedValue.COMPLEX_UNIT_DIP
        views.setViewLayoutMargin(stackId, RemoteViews.MARGIN_LEFT, m.left, dp)
        views.setViewLayoutMargin(stackId, RemoteViews.MARGIN_TOP, m.top, dp)
        views.setViewLayoutMargin(stackId, RemoteViews.MARGIN_RIGHT, m.right, dp)
        views.setViewLayoutMargin(stackId, RemoteViews.MARGIN_BOTTOM, m.bottom, dp)
    }
}
