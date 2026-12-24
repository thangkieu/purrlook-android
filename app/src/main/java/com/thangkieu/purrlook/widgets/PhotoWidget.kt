package com.thangkieu.purrlook.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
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
import kotlin.random.Random

/**
 * The photo slider. It uses Android's flipper view, one photo at a time: tap the photo and the next one
 * slides in from the side. With "Slide by itself" on, the flipper also moves on every 12 seconds
 * while the widget is on screen.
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
        if (intent.action == ACTION_NEXT && id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            // Only the flipper moves; the rest of the widget stays as it is. The widget is told which photo
            // to show, not just "next", because Android keeps a widget's last update and drops "next" from it.
            val prefs = drawn(context)
            val layout = prefs.getInt(id.toString(), R.layout.widget_photo)
            val count = prefs.getInt(countKey(id), 0)
            val shown = Slides.nextIndex(prefs.getInt(shownKey(id), 0), count)
            prefs.edit().putInt(shownKey(id), shown).apply()
            Log.i(TAG, "tap on widget $id: photo $shown of $count")
            val views = RemoteViews(context.packageName, layout)
            views.setDisplayedChild(R.id.flipper, shown)
            AppWidgetManager.getInstance(context).partiallyUpdateAppWidget(id, views)
            return
        }
        super.onReceive(context, intent)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Store.update(context) { st -> st.withoutWidgets(appWidgetIds.toList()) }
                val drawn = drawn(context).edit()
                appWidgetIds.forEach { drawn.remove(it.toString()).remove(countKey(it)).remove(shownKey(it)) }
                drawn.apply()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_NEXT = "com.thangkieu.purrlook.PHOTO_NEXT"
        private const val TAG = "PhotoWidget"

        private fun countKey(id: Int) = "$id.count"
        private fun shownKey(id: Int) = "$id.shown"

        private fun layoutFor(state: AppState, id: Int) = if (state.autoFor(id)) R.layout.widget_photo_auto else R.layout.widget_photo

        /** Which layout each widget last got, so a data change can keep the photo you are on. */
        private fun drawn(context: Context) = context.getSharedPreferences("photo_widgets", Context.MODE_PRIVATE)

        /** Redraws every photo widget from scratch, such as after you picked an album for one. */
        suspend fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PhotoWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val state = Store.get(context)
            ids.forEach { draw(context, manager, it, state) }
        }

        /** New photos or settings: draw every photo widget again with the album as it is now. */
        suspend fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PhotoWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val state = Store.get(context)
            ids.forEach { draw(context, manager, it, state) }
        }

        fun draw(context: Context, manager: AppWidgetManager, id: Int, state: AppState) {
            val views = RemoteViews(context.packageName, layoutFor(state, id))
            val service = Intent(context, PhotoWidgetService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            // Each widget needs its own intent data, or Android hands every widget the same list.
            service.data = Uri.parse(service.toUri(Intent.URI_INTENT_SCHEME))
            val count: Int
            if (Build.VERSION.SDK_INT >= 31) {
                // The photos travel with the widget update itself, so a new album or new photos show at once
                // and every photo keeps its tap. The home screen reads each photo straight from Purr Widgets.
                val (items, n) = items(context, id, state)
                views.setRemoteAdapter(R.id.flipper, items)
                count = n
            } else {
                @Suppress("DEPRECATION")
                views.setRemoteAdapter(R.id.flipper, service)
                count = state.albumFor(id)?.photos.orEmpty().distinct().size
            }
            // A fresh draw starts at the first photo of the new order.
            views.setDisplayedChild(R.id.flipper, 0)
            views.setEmptyView(R.id.flipper, R.id.empty)
            // Tapping a photo shows the next one. Photos in a list can only share one tap action,
            // so the template is the "next" broadcast and each photo fills in nothing.
            val next = PendingIntent.getBroadcast(
                context,
                id,
                Intent(context, PhotoWidgetProvider::class.java)
                    .setAction(ACTION_NEXT)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            views.setPendingIntentTemplate(R.id.flipper, next)
            // With no photos yet, a tap opens Purr Widgets to pick some.
            val open = PendingIntent.getActivity(
                context,
                id,
                openApp(context, 1),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.empty, open)
            manager.updateAppWidget(id, views)
            if (Build.VERSION.SDK_INT < 31) {
                @Suppress("DEPRECATION")
                manager.notifyAppWidgetViewDataChanged(id, R.id.flipper)
            }
            drawn(context).edit()
                .putInt(id.toString(), layoutFor(state, id))
                .putInt(countKey(id), count)
                .putInt(shownKey(id), 0)
                .apply()
        }

        /** Every photo of the widget's album, in the order it shows them, each opening the next on a tap. */
        @androidx.annotation.RequiresApi(31)
        private fun items(context: Context, id: Int, state: AppState): Pair<RemoteViews.RemoteCollectionItems, Int> {
            val names = Slides.forWidget(state.albumFor(id)?.photos.orEmpty(), state.shuffleFor(id), Random.nextLong())
            val layout = if (state.fillFor(id)) R.layout.photo_item_fill else R.layout.photo_item_fit
            val homes = Photos.homeApps(context)
            val builder = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(2)
            var count = 0
            names.forEach { name ->
                val uri = Photos.shareWith(context, name, homes) ?: return@forEach
                val item = RemoteViews(context.packageName, layout)
                item.setImageViewUri(R.id.photo, uri)
                item.setOnClickFillInIntent(R.id.photo, Intent())
                builder.addItem(name.hashCode().toLong(), item)
                count++
            }
            return builder.build() to count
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
    private var box = 600 to 600

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val state = runBlocking { Store.get(context) }
        val a = state.albumFor(widgetId)
        fill = state.fillFor(widgetId)
        // A new order each time the photos load, so Shuffle doesn't repeat the same sequence.
        photos = Slides.forWidget(a?.photos.orEmpty(), state.shuffleFor(widgetId), Random.nextLong())
        box = widgetBox()
    }

    /** The widget's size in pixels, from what the launcher reports, so photos load no bigger than shown. */
    private fun widgetBox(): Pair<Int, Int> {
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        val density = context.resources.displayMetrics.density
        val wDp = maxOf(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH), options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH))
        val hDp = maxOf(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT), options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT))
        val w = (if (wDp > 0) wDp else 300) * density
        val h = (if (hDp > 0) hDp else 300) * density
        return w.toInt() to h.toInt()
    }

    override fun onDestroy() {}

    override fun getCount(): Int = photos.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, if (fill) R.layout.photo_item_fill else R.layout.photo_item_fit)
        val name = photos.getOrNull(position)
        val bitmap = name?.let { Photos.loadForWidget(context, it, box.first, box.second, fill) }
        if (bitmap != null) views.setImageViewBitmap(R.id.photo, bitmap)
        views.setOnClickFillInIntent(R.id.photo, Intent())
        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 2

    override fun getItemId(position: Int): Long = (photos.getOrNull(position)?.hashCode() ?: position).toLong()

    override fun hasStableIds(): Boolean = true
}
