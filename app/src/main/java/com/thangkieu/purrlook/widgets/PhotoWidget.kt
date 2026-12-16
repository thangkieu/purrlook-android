package com.thangkieu.purrlook.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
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
 * The photo slider. It uses Android's own flipper view, so the launcher turns the pages by itself
 * while the home screen is showing, with no work for Purrlook in the background.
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

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if ((intent.action == ACTION_NEXT || intent.action == ACTION_PREVIOUS) && id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val manager = AppWidgetManager.getInstance(context)
            val layout = manager.getAppWidgetInfo(id)?.let { currentLayout(context) } ?: return
            val views = RemoteViews(context.packageName, layout)
            if (intent.action == ACTION_NEXT) views.showNext(R.id.flipper) else views.showPrevious(R.id.flipper)
            manager.partiallyUpdateAppWidget(id, views)
            return
        }
        super.onReceive(context, intent)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Store.update(context) { st -> st.copy(widgetAlbum = st.widgetAlbum - appWidgetIds.toSet()) }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_NEXT = "com.thangkieu.purrlook.PHOTO_NEXT"
        const val ACTION_PREVIOUS = "com.thangkieu.purrlook.PHOTO_PREVIOUS"

        private fun layoutFor(state: AppState) = if (state.slideAuto) R.layout.widget_photo_auto else R.layout.widget_photo

        private fun currentLayout(context: Context): Int = layoutFor(runBlocking { Store.get(context) })

        suspend fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PhotoWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val state = Store.get(context)
            ids.forEach { draw(context, manager, it, state) }
        }

        fun draw(context: Context, manager: AppWidgetManager, id: Int, state: AppState) {
            val views = RemoteViews(context.packageName, layoutFor(state))
            val service = Intent(context, PhotoWidgetService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            // Each widget needs its own intent data, or Android hands every widget the same list.
            service.data = Uri.parse(service.toUri(Intent.URI_INTENT_SCHEME))
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(R.id.flipper, service)
            views.setEmptyView(R.id.flipper, R.id.empty)
            views.setOnClickPendingIntent(R.id.previous, arrow(context, id, ACTION_PREVIOUS))
            views.setOnClickPendingIntent(R.id.next, arrow(context, id, ACTION_NEXT))
            val open = PendingIntent.getActivity(
                context,
                id,
                openApp(context, 1),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            views.setPendingIntentTemplate(R.id.flipper, open)
            views.setOnClickPendingIntent(R.id.empty, open)
            manager.updateAppWidget(id, views)
            @Suppress("DEPRECATION")
            manager.notifyAppWidgetViewDataChanged(id, R.id.flipper)
        }

        private fun arrow(context: Context, id: Int, action: String): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                id * 2 + if (action == ACTION_NEXT) 1 else 0,
                Intent(context, PhotoWidgetProvider::class.java)
                    .setAction(action)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}

class PhotoWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        PhotoFactory(applicationContext, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1))
}

private class PhotoFactory(private val context: Context, private val widgetId: Int) : RemoteViewsService.RemoteViewsFactory {
    private var photos: List<String> = emptyList()
    private var album = ""
    private var fill = true

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val state = runBlocking { Store.get(context) }
        val a = state.albumFor(widgetId)
        album = a?.name ?: ""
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
        views.setTextViewText(R.id.caption, Slides.caption(position, photos.size, album))
        views.setOnClickFillInIntent(R.id.photo, Intent())
        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 2

    override fun getItemId(position: Int): Long = (photos.getOrNull(position)?.hashCode() ?: position).toLong()

    override fun hasStableIds(): Boolean = true
}
