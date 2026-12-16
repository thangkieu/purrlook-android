package com.thangkieu.purrlook.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Slides
import com.thangkieu.purrlook.data.Photos
import com.thangkieu.purrlook.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * The photo slider. It is a stack of photos in Android's stack view, the one widget view that takes
 * a swipe on the home screen: swipe up or down to change photo. With "Slide by itself" on, the
 * launcher moves to the next photo by itself while the home screen is showing.
 */
class PhotoWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val state = Store.get(context)
                appWidgetIds.forEach { draw(context, manager, it, state) }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        // A resize moves the stack so the front photo still fills the widget.
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                draw(context, manager, appWidgetId, Store.get(context))
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Store.update(context) { st -> st.copy(widgetAlbum = st.widgetAlbum - appWidgetIds.toSet()) }
                val drawn = drawn(context).edit()
                appWidgetIds.forEach { drawn.remove(it.toString()) }
                drawn.apply()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** Auto-sliding uses a stack with its own id, the one the widget info names for the launcher to advance. */
        private fun stackFor(state: AppState) = if (state.slideAuto) R.id.stack_auto else R.id.stack

        private fun layoutFor(state: AppState) = if (state.slideAuto) R.layout.widget_photo_auto else R.layout.widget_photo

        /** Which layout each widget last got, so a data change can keep the photo you swiped to. */
        private fun drawn(context: Context) = context.getSharedPreferences("photo_widgets", Context.MODE_PRIVATE)

        /** Redraws every photo widget from scratch, such as after you picked an album for one. */
        suspend fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PhotoWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val state = Store.get(context)
            ids.forEach { draw(context, manager, it, state) }
        }

        /** New photos or settings: reload the photos in place, and redraw only a widget whose layout changed. */
        suspend fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PhotoWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val state = Store.get(context)
            val prefs = drawn(context)
            ids.forEach { id ->
                if (prefs.getInt(id.toString(), 0) != layoutFor(state)) {
                    draw(context, manager, id, state)
                } else {
                    @Suppress("DEPRECATION")
                    manager.notifyAppWidgetViewDataChanged(id, stackFor(state))
                }
            }
        }

        fun draw(context: Context, manager: AppWidgetManager, id: Int, state: AppState) {
            val stack = stackFor(state)
            val views = RemoteViews(context.packageName, layoutFor(state))
            val service = Intent(context, PhotoWidgetService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            // Each widget needs its own intent data, or Android hands every widget the same list.
            service.data = Uri.parse(service.toUri(Intent.URI_INTENT_SCHEME))
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(stack, service)
            views.setEmptyView(stack, R.id.empty)
            StackSize.fill(manager, id, views, stack)
            val open = PendingIntent.getActivity(
                context,
                id,
                openApp(context, 1),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            views.setPendingIntentTemplate(stack, open)
            views.setOnClickPendingIntent(R.id.empty, open)
            manager.updateAppWidget(id, views)
            @Suppress("DEPRECATION")
            manager.notifyAppWidgetViewDataChanged(id, stack)
            drawn(context).edit().putInt(id.toString(), layoutFor(state)).apply()
        }
    }
}

class PhotoWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        PhotoFactory(applicationContext, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1))
}

private class PhotoFactory(private val context: Context, private val widgetId: Int) : RemoteViewsService.RemoteViewsFactory {
    private var photos: List<String> = emptyList()
    private var fill = true

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val state = runBlocking { Store.get(context) }
        val a = state.albumFor(widgetId)
        fill = state.fill
        // Shuffle once a day, so the order stays put while you look at it.
        val seed = widgetId * 31L + System.currentTimeMillis() / 86_400_000L
        photos = Slides.order(a?.photos.orEmpty(), state.shuffle, seed)
    }

    override fun onDestroy() {}

    override fun getCount(): Int = photos.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, if (fill) R.layout.photo_item_fill else R.layout.photo_item_fit)
        val name = photos.getOrNull(position)
        val bitmap = name?.let { Photos.load(context, it, 900) }
        if (bitmap != null) views.setImageViewBitmap(R.id.photo, bitmap)
        val dots = pageDots(position, photos.size)
        views.setTextViewText(R.id.dots, dots)
        views.setViewVisibility(R.id.dots, if (dots.isEmpty()) View.GONE else View.VISIBLE)
        views.setOnClickFillInIntent(R.id.photo, Intent())
        return views
    }

    /** Dots under the photo, the one for this photo lit. One photo gets none. */
    private fun pageDots(position: Int, count: Int): CharSequence {
        if (count < 2) return ""
        val d = Slides.dots(position, count)
        val text = SpannableStringBuilder()
        repeat(d.shown) { i ->
            if (i > 0) text.append("  ")
            val start = text.length
            text.append("●")
            text.setSpan(ForegroundColorSpan(if (i == d.lit) 0xFFFFFFFF.toInt() else 0x80FFFFFF.toInt()), start, text.length, 0)
        }
        return text
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 2

    override fun getItemId(position: Int): Long = (photos.getOrNull(position)?.hashCode() ?: position).toLong()

    override fun hasStableIds(): Boolean = true
}
