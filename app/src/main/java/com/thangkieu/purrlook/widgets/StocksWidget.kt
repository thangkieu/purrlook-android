package com.thangkieu.purrlook.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.thangkieu.purrlook.MainActivity
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.Watchlist
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.work.Refresh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * The stock widget. Each watchlist is a card in Android's stack view, the one widget view that
 * takes a swipe on the home screen: swipe the cards up or down to change list. A list with one
 * ticker, or any list on a small widget, shows its first ticker big with today's chart.
 *
 * Keeps its old class name so widgets placed with build 1 keep working.
 */
class StocksWidgetReceiver : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        Refresh.schedule(context)
        Refresh.now(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val state = Store.get(context)
                appWidgetIds.forEach { manager.updateAppWidget(it, frame(context, it, state)) }
                manager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.stack)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        // A resize moves the stack so its front card still fills the widget, and the cards pick a layout for the new size.
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                manager.updateAppWidget(appWidgetId, frame(context, appWidgetId, Store.get(context)))
                manager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.stack)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            Refresh.now(context)
            return
        }
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if ((intent.action == ACTION_NEXT || intent.action == ACTION_PREVIOUS) && id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            // Turn the stack in place, keeping everything else on the widget as it is.
            val views = RemoteViews(context.packageName, R.layout.widget_stocks)
            if (intent.action == ACTION_NEXT) views.showNext(R.id.stack) else views.showPrevious(R.id.stack)
            AppWidgetManager.getInstance(context).partiallyUpdateAppWidget(id, views)
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_REFRESH = "com.thangkieu.purrlook.STOCKS_REFRESH"
        const val ACTION_NEXT = "com.thangkieu.purrlook.STOCKS_NEXT"
        const val ACTION_PREVIOUS = "com.thangkieu.purrlook.STOCKS_PREVIOUS"
        const val EXTRA_LIST = "list"

        fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, StocksWidgetReceiver::class.java))

        /** New prices: only the cards change, so the list you swiped to stays in front. The arrows show once there are two lists. */
        suspend fun refreshCards(context: Context) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val manager = AppWidgetManager.getInstance(context)
            val several = Store.get(context).watchlists.size > 1
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_stocks)
                views.setViewVisibility(R.id.nav, if (several) View.VISIBLE else View.GONE)
                manager.partiallyUpdateAppWidget(id, views)
            }
            manager.notifyAppWidgetViewDataChanged(ids, R.id.stack)
        }

        /** New theme: recolour the frame in place, then the cards. */
        fun restyle(context: Context, state: AppState) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val manager = AppWidgetManager.getInstance(context)
            val tint = Tint(context, state.themeMode)
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_stocks)
                tint.card(views, R.id.empty)
                tint.text(views, R.id.empty, Role.Muted)
                tint.chip(views, R.id.refresh)
                tint.chip(views, R.id.previous)
                tint.chip(views, R.id.next)
                manager.partiallyUpdateAppWidget(id, views)
            }
            manager.notifyAppWidgetViewDataChanged(ids, R.id.stack)
        }

        private fun frame(context: Context, id: Int, state: AppState): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_stocks)
            val service = Intent(context, StocksWidgetService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            // Each widget needs its own address, or Android hands every widget the same cards.
            service.data = Uri.parse(service.toUri(Intent.URI_INTENT_SCHEME))
            views.setRemoteAdapter(R.id.stack, service)
            views.setEmptyView(R.id.stack, R.id.empty)
            StackSize.fill(AppWidgetManager.getInstance(context), id, views, R.id.stack)

            val open = Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_TAB, 0)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            views.setPendingIntentTemplate(
                R.id.stack,
                PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE),
            )
            views.setOnClickPendingIntent(
                R.id.empty,
                PendingIntent.getActivity(context, 10_000 + id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            views.setOnClickPendingIntent(
                R.id.refresh,
                PendingIntent.getBroadcast(
                    context, id,
                    Intent(context, StocksWidgetReceiver::class.java).setAction(ACTION_REFRESH),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            val tint = Tint(context, state.themeMode)
            tint.card(views, R.id.empty)
            tint.text(views, R.id.empty, Role.Muted)
            tint.chip(views, R.id.refresh)
            views.setViewVisibility(R.id.nav, if (state.watchlists.size > 1) View.VISIBLE else View.GONE)
            views.setOnClickPendingIntent(R.id.previous, turn(context, id, ACTION_PREVIOUS))
            views.setOnClickPendingIntent(R.id.next, turn(context, id, ACTION_NEXT))
            tint.chip(views, R.id.previous)
            tint.chip(views, R.id.next)
            return views
        }
    }
}

private fun turn(context: Context, id: Int, action: String): PendingIntent =
    PendingIntent.getBroadcast(
        context,
        id * 4 + if (action == StocksWidgetReceiver.ACTION_NEXT) 1 else 2,
        Intent(context, StocksWidgetReceiver::class.java)
            .setAction(action)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

class StocksWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        StockCards(applicationContext, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID))
}

private class StockCards(private val context: Context, private val widgetId: Int) : RemoteViewsService.RemoteViewsFactory {
    private var state = AppState()

    override fun onCreate() {}
    override fun onDestroy() {}

    override fun onDataSetChanged() {
        state = runBlocking { Store.get(context) }
    }

    override fun getCount() = state.watchlists.size
    override fun getViewTypeCount() = 1
    override fun hasStableIds() = true
    override fun getItemId(position: Int) = state.watchlists.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()
    override fun getLoadingView(): RemoteViews? = null

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_stock_card)
        val list = state.watchlists.getOrNull(position) ?: return views
        val tint = Tint(context, state.themeMode)
        tint.card(views, R.id.card)

        views.setTextViewText(R.id.list_name, list.name)
        tint.text(views, R.id.list_name, Role.Accent)
        tint.text(views, R.id.header_time, Role.Muted)

        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110).takeIf { it > 0 } ?: 110
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110).takeIf { it > 0 } ?: 110
        val compact = widthDp < 200
        val several = state.watchlists.size > 1

        var extra = 0
        var timeOnTop = false
        when {
            list.symbols.isEmpty() -> {
                views.setViewVisibility(R.id.header, View.VISIBLE)
                views.setTextViewText(R.id.header_time, "")
                views.setViewVisibility(R.id.single, View.GONE)
                views.setViewVisibility(R.id.rows, View.GONE)
            }
            compact || list.symbols.size == 1 -> {
                // The design's small card has no list name; show it only when there are lists to swipe between.
                views.setViewVisibility(R.id.header, if (several) View.VISIBLE else View.GONE)
                views.setTextViewText(R.id.header_time, "")
                single(views, tint, list.symbols.first(), widthDp, heightDp, compact, several)
                extra = list.symbols.size - 1
            }
            else -> {
                views.setViewVisibility(R.id.header, View.VISIBLE)
                views.setViewVisibility(R.id.single, View.GONE)
                views.setViewVisibility(R.id.rows, View.VISIBLE)
                views.removeAllViews(R.id.rows)
                timeOnTop = state.quotesUpdatedAt > 0
                views.setTextViewText(R.id.header_time, if (timeOnTop) "Delayed · " + Format.clock(state.quotesUpdatedAt) else "")
                // The top line and the footer take about 66dp; each row about 24dp.
                val fit = ((heightDp - 66) / 24).coerceIn(1, 10)
                list.symbols.take(fit).forEach { views.addView(R.id.rows, row(tint, it)) }
                extra = list.symbols.size - fit
            }
        }

        val foot = footer(list, position, extra, timeOnTop)
        views.setTextViewText(R.id.footer, foot)
        views.setViewVisibility(R.id.footer, if (foot.isEmpty()) View.GONE else View.VISIBLE)
        tint.text(views, R.id.footer, Role.Muted)
        views.setOnClickFillInIntent(R.id.card, Intent().putExtra(StocksWidgetReceiver.EXTRA_LIST, list.id))
        return views
    }

    private fun single(views: RemoteViews, tint: Tint, symbol: String, widthDp: Int, heightDp: Int, compact: Boolean, header: Boolean) {
        views.setViewVisibility(R.id.single, View.VISIBLE)
        views.setViewVisibility(R.id.rows, View.GONE)
        val q = state.quotes[symbol]
        views.setTextViewText(R.id.symbol, Format.shortSymbol(symbol))
        tint.text(views, R.id.symbol, Role.Text)
        // "London · Vanguard S&P 500", like the design's "London · ETF".
        val name = listOf(Format.place(symbol), state.displayName(symbol)).filter { it.isNotBlank() }.distinct().joinToString(" · ")
        views.setTextViewText(R.id.name, name)
        tint.text(views, R.id.name, Role.Muted)
        views.setTextViewText(R.id.price, q?.let { Format.price(it.price, it.currency) } ?: "–")
        tint.text(views, R.id.price, Role.Text)
        views.setTextViewText(R.id.change, Format.percent(q?.changePercent))
        tint.text(views, R.id.change, changeRole(q?.changePercent))

        // A wide card puts today's chart beside the price; a small one puts it under, when there's room.
        val density = context.resources.displayMetrics.density
        val textHdp = 112 + (if (header) 18 else 0)
        val sideWdp = (widthDp - 36 - 150 - 14).coerceAtLeast(0)
        val side = !compact && sideWdp >= 60
        val chartWdp = if (side) sideWdp else (widthDp - 36).coerceAtLeast(0)
        val chartHdp = if (side) 96 else (heightDp - textHdp - 46).coerceAtLeast(0)
        val bmp = q?.points?.let {
            ChartBitmap.draw(
                it, q.previousClose,
                (chartWdp * density).toInt().coerceAtMost(640),
                (chartHdp * density).toInt().coerceAtMost(280),
                density,
            )
        }
        val target = if (side) R.id.chart_side else R.id.chart
        val other = if (side) R.id.chart else R.id.chart_side
        views.setViewVisibility(other, View.GONE)
        if (bmp != null && chartHdp >= 24) {
            views.setViewVisibility(target, View.VISIBLE)
            views.setImageViewBitmap(target, bmp)
        } else {
            views.setViewVisibility(target, View.GONE)
        }
    }

    private fun row(tint: Tint, symbol: String): RemoteViews {
        val r = RemoteViews(context.packageName, R.layout.widget_stock_row)
        val q = state.quotes[symbol]
        r.setTextViewText(R.id.row_symbol, Format.shortSymbol(symbol))
        tint.text(r, R.id.row_symbol, Role.Text)
        r.setTextViewText(R.id.row_tag, Format.market(symbol))
        tint.text(r, R.id.row_tag, Role.Muted)
        tint.tag(r, R.id.row_tag)
        r.setTextViewText(R.id.row_price, q?.let { Format.price(it.price, it.currency) } ?: "–")
        tint.text(r, R.id.row_price, Role.Text)
        r.setTextViewText(R.id.row_change, Format.percent(q?.changePercent))
        tint.text(r, R.id.row_change, changeRole(q?.changePercent))
        return r
    }

    private fun footer(list: Watchlist, position: Int, extra: Int, timeOnTop: Boolean): String {
        val parts = mutableListOf<String>()
        when {
            list.symbols.isEmpty() -> parts += "No tickers in this list yet"
            state.stocksError != null && state.quotesUpdatedAt == 0L -> parts += state.stocksError!!
            state.quotesUpdatedAt == 0L -> parts += "Open Purrlook to load prices"
            !timeOnTop -> parts += "Delayed · " + Format.clock(state.quotesUpdatedAt)
        }
        if (extra > 0) parts += "+$extra more"
        if (state.watchlists.size > 1) parts += "${position + 1} of ${state.watchlists.size}"
        return parts.joinToString(" · ")
    }

    private fun changeRole(p: Double?) = when (Format.direction(p)) {
        1 -> Role.Up
        -1 -> Role.Down
        else -> Role.Muted
    }
}
