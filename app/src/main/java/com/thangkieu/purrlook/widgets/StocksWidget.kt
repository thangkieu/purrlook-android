package com.thangkieu.purrlook.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.thangkieu.purrlook.MainActivity
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.Watchlist
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.work.Kind
import com.thangkieu.purrlook.work.Refresh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The stock widget: one watchlist at a time on a single card, with previous and next buttons
 * to change list. A list with one ticker, or any list on a small widget, shows its first ticker
 * big with today's chart. A wide widget with three or more tickers shows the first big on the left
 * and the rest as a list on the right. A list of exactly two tickers shows them side by side, each with its chart.
 *
 * Every change redraws the whole widget from saved data, so nothing on it depends on what the
 * launcher kept from before.
 *
 * Keeps its old class name so widgets placed with build 1 keep working.
 */
class StocksWidgetReceiver : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        Refresh.schedule(context)
        Refresh.now(context, Kind.Stocks)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        async { appWidgetIds.forEach { draw(context, manager, it, Store.get(context)) } }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        // The card picks its layout from the widget's size.
        async { draw(context, manager, appWidgetId, Store.get(context)) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val prefs = shown(context).edit()
        appWidgetIds.forEach { prefs.remove(it.toString()) }
        prefs.apply()
        forget(context, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        when {
            intent.action == ACTION_REFRESH -> async { Refresh.tap(context, Kind.Stocks) }
            (intent.action == ACTION_NEXT || intent.action == ACTION_PREVIOUS) && id != AppWidgetManager.INVALID_APPWIDGET_ID -> async {
                val state = Store.get(context)
                val lists = state.watchlists
                val manager = AppWidgetManager.getInstance(context)
                if (lists.size > 1) {
                    val now = indexFor(context, id, state)
                    val forward = intent.action == ACTION_NEXT
                    val next = (now + (if (forward) 1 else -1) + lists.size) % lists.size
                    shown(context).edit().putString(id.toString(), lists[next].id).apply()
                    // Slide from the old list to the new one, the way the arrow points; plain redraw if that fails.
                    if (!slide(context, manager, id, state, now, next, forward)) draw(context, manager, id, state)
                } else {
                    draw(context, manager, id, state)
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    /** Runs [work] off the main thread and keeps the receiver alive until it ends. */
    private fun async(work: suspend () -> Unit) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                work()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.thangkieu.purrlook.STOCKS_REFRESH"
        const val ACTION_NEXT = "com.thangkieu.purrlook.STOCKS_NEXT"
        const val ACTION_PREVIOUS = "com.thangkieu.purrlook.STOCKS_PREVIOUS"
        const val EXTRA_LIST = "list"

        fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, StocksWidgetReceiver::class.java))

        /** Which list each widget shows, by list id, so a renamed or reordered list stays put. */
        private fun shown(context: Context) = context.getSharedPreferences("stock_widgets", Context.MODE_PRIVATE)

        /** The list a widget shows, by list id. */
        fun listIdFor(context: Context, id: Int): String? = shown(context).getString(id.toString(), null)

        /** Sets the list a widget shows, from its setup screen. */
        fun show(context: Context, id: Int, listId: String) {
            shown(context).edit().putString(id.toString(), listId).apply()
        }

        private fun indexFor(context: Context, id: Int, state: AppState): Int {
            val listId = shown(context).getString(id.toString(), null)
            return state.watchlists.indexOfFirst { it.id == listId }.coerceAtLeast(0)
        }

        /** New prices or lists: redraw every stock widget. */
        suspend fun refreshCards(context: Context) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val manager = AppWidgetManager.getInstance(context)
            val state = Store.get(context)
            ids.forEach { draw(context, manager, it, state) }
        }

        /** New theme: the same full redraw picks up the new colours. */
        suspend fun restyle(context: Context, state: AppState) {
            val manager = AppWidgetManager.getInstance(context)
            ids(context).forEach { draw(context, manager, it, state) }
        }

        fun draw(context: Context, manager: AppWidgetManager, id: Int, state: AppState) {
            val views = runCatching { StockCard(context, state, id).build(id, indexFor(context, id, state)) }
                .getOrElse { StockCard(context, state, id).problem() }
            manager.updateAppWidget(id, views)
        }

        /**
         * Puts the old and the new list in a flipper, then flips to the new one, so it slides in. A later
         * redraw (a refresh, a new price) goes back to the plain layout, which looks the same.
         */
        private fun slide(context: Context, manager: AppWidgetManager, id: Int, state: AppState, from: Int, to: Int, forward: Boolean): Boolean = runCatching {
            val layout = if (forward) R.layout.widget_stocks_flip_next else R.layout.widget_stocks_flip_prev
            val old = StockCard(context, state, id).build(id, from)
            val new = StockCard(context, state, id).build(id, to)
            val both = RemoteViews(context.packageName, layout)
            both.removeAllViews(R.id.flip)
            both.addView(R.id.flip, old)
            both.addView(R.id.flip, new)
            both.setDisplayedChild(R.id.flip, 0)
            manager.updateAppWidget(id, both)
            val flip = RemoteViews(context.packageName, layout)
            flip.setDisplayedChild(R.id.flip, 1)
            manager.partiallyUpdateAppWidget(id, flip)
            true
        }.getOrDefault(false)

        internal fun openIntent(context: Context, id: Int, listId: String?): PendingIntent {
            val open = Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_TAB, 0)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (listId != null) open.putExtra(EXTRA_LIST, listId)
            return PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        internal fun broadcast(context: Context, id: Int, action: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                id * 4 + code,
                Intent(context, StocksWidgetReceiver::class.java)
                    .setAction(action)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}

/** Draws one stock widget: the card for one watchlist, the refresh button and the arrows. */
private class StockCard(private val context: Context, private val state: AppState, widgetId: Int) {
    private val tint = Tint(context, state.lookFor(widgetId), state.backdropFor(widgetId))

    /** Shown only if drawing the card fails, so the widget never goes blank. */
    fun problem(): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_stocks)
        clear(views)
        views.setViewVisibility(R.id.card, View.GONE)
        views.setViewVisibility(R.id.nav, View.GONE)
        views.setViewVisibility(R.id.empty, View.VISIBLE)
        views.setTextViewText(R.id.empty, "Couldn't draw this list. Tap to open Purr Widgets.")
        tint.card(views, R.id.empty)
        tint.text(views, R.id.empty, Role.Muted)
        return views
    }

    fun build(widgetId: Int, index: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_stocks)
        clear(views)
        val lists = state.watchlists
        val list = lists.getOrNull(index)

        views.setOnClickPendingIntent(R.id.refresh, StocksWidgetReceiver.broadcast(context, widgetId, StocksWidgetReceiver.ACTION_REFRESH, 0))
        views.setOnClickPendingIntent(R.id.previous, StocksWidgetReceiver.broadcast(context, widgetId, StocksWidgetReceiver.ACTION_PREVIOUS, 2))
        views.setOnClickPendingIntent(R.id.next, StocksWidgetReceiver.broadcast(context, widgetId, StocksWidgetReceiver.ACTION_NEXT, 1))
        tint.chip(views, R.id.refresh)
        // While a refresh you started runs, a spinner stands in for the arrow.
        val busy = state.busy(Kind.Stocks.key)
        views.setViewVisibility(R.id.refresh, if (busy) View.GONE else View.VISIBLE)
        views.setViewVisibility(R.id.refresh_busy, if (busy) View.VISIBLE else View.GONE)
        tint.chipBack(views, R.id.refresh_busy)
        tint.chip(views, R.id.previous)
        tint.chip(views, R.id.next)
        val arrows = if (lists.size > 1) View.VISIBLE else View.GONE
        views.setViewVisibility(R.id.nav, arrows)
        views.setViewVisibility(R.id.header_gap, arrows)

        val open = StocksWidgetReceiver.openIntent(context, widgetId, list?.id)
        if (list == null) {
            views.setViewVisibility(R.id.card, View.GONE)
            views.setViewVisibility(R.id.empty, View.VISIBLE)
            views.setOnClickPendingIntent(R.id.empty, open)
            tint.card(views, R.id.empty)
            tint.text(views, R.id.empty, Role.Muted)
            return views
        }
        views.setOnClickPendingIntent(R.id.card, open)
        tint.card(views, R.id.card)

        views.setTextViewText(R.id.list_name, list.name)
        tint.text(views, R.id.list_name, Role.Accent)
        tint.text(views, R.id.header_time, Role.Muted)

        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110).takeIf { it > 0 } ?: 110
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110).takeIf { it > 0 } ?: 110
        val compact = widthDp < 200
        val several = lists.size > 1

        var extra = 0
        val shape = StockShape.of(list.symbols.size, widthDp)
        val split = shape == StockShape.Split
        val pair = shape == StockShape.Pair
        val singleCard = shape == StockShape.Single
        // The design's small card has no list name; show it only when there are lists to switch between.
        val headerShown = !singleCard || several
        // "Updated · time" stays in one place for every list on this widget: on top beside the list name
        // when the widget is wide enough for both, otherwise in the footer.
        val timeOnTop = headerShown && !compact && state.quotesUpdatedAt > 0
        views.setViewVisibility(R.id.header, if (headerShown) View.VISIBLE else View.GONE)
        views.setTextViewText(R.id.header_time, if (timeOnTop) "Updated · " + Format.clock(state.quotesUpdatedAt) else "")
        when {
            list.symbols.isEmpty() -> {
                views.setViewVisibility(R.id.single, View.GONE)
                views.setViewVisibility(R.id.rows, View.GONE)
            }
            pair -> {
                views.setViewVisibility(R.id.single, View.GONE)
                views.setViewVisibility(R.id.rows, View.GONE)
                views.setViewVisibility(R.id.pair, View.VISIBLE)
                views.removeAllViews(R.id.pair)
                val colWdp = ((widthDp - 36 - 14) / 2).coerceAtLeast(40)
                val chartHdp = heightDp - (if (headerShown) 18 else 0) - 80 - 46
                views.addView(R.id.pair, column(list.symbols[0], colWdp, chartHdp))
                views.addView(R.id.pair, RemoteViews(context.packageName, R.layout.widget_stock_gap))
                views.addView(R.id.pair, column(list.symbols[1], colWdp, chartHdp))
            }
            split -> {
                single(views, list.symbols.first(), widthDp, heightDp, compact = true, header = headerShown, split = true)
                views.setViewVisibility(R.id.split_gap, View.VISIBLE)
                views.setViewVisibility(R.id.rows, View.VISIBLE)
                views.removeAllViews(R.id.rows)
                val fit = ((heightDp - 66) / 24).coerceIn(1, 10)
                val rest = list.symbols.drop(1)
                rest.take(fit).forEach { views.addView(R.id.rows, row(it, compact = true)) }
                extra = rest.size - fit
            }
            singleCard -> {
                single(views, list.symbols.first(), widthDp, heightDp, compact, several)
                extra = list.symbols.size - 1
            }
            else -> {
                views.setViewVisibility(R.id.single, View.GONE)
                views.setViewVisibility(R.id.rows, View.VISIBLE)
                views.removeAllViews(R.id.rows)
                // The top line and the footer take about 66dp; each row about 24dp.
                val fit = ((heightDp - 66) / 24).coerceIn(1, 10)
                list.symbols.take(fit).forEach { views.addView(R.id.rows, row(it)) }
                extra = list.symbols.size - fit
            }
        }

        val foot = footer(list, index, extra, timeOnTop)
        views.setTextViewText(R.id.footer, foot)
        views.setViewVisibility(R.id.footer, if (foot.isEmpty()) View.GONE else View.VISIBLE)
        tint.text(views, R.id.footer, Role.Muted)
        return views
    }

    /**
     * The launcher keeps the widget's views and replays each update onto them when the layout is the
     * same, so anything an earlier list showed (the two columns, the list on the right, a hidden name,
     * a smaller price) stays unless this update puts it back. Start every update from the layout's defaults.
     */
    private fun clear(views: RemoteViews) {
        StockShape.HIDDEN_EACH_DRAW.forEach { views.setViewVisibility(it, View.GONE) }
        StockShape.EMPTIED_EACH_DRAW.forEach { views.removeAllViews(it) }
        views.setViewVisibility(R.id.card, View.VISIBLE)
        views.setViewVisibility(R.id.header, View.VISIBLE)
        views.setViewVisibility(R.id.name, View.VISIBLE)
        views.setViewVisibility(R.id.chart, View.VISIBLE)
        views.setTextViewTextSize(R.id.price, TypedValue.COMPLEX_UNIT_SP, 30f)
    }

    private fun single(views: RemoteViews, symbol: String, widthDp: Int, heightDp: Int, compact: Boolean, header: Boolean, split: Boolean = false) {
        views.setViewVisibility(R.id.single, View.VISIBLE)
        views.setViewVisibility(R.id.rows, View.GONE)
        val q = state.quotes[symbol]
        views.setTextViewText(R.id.symbol, Format.shortSymbol(symbol))
        tint.text(views, R.id.symbol, Role.Text)
        // "London · Vanguard S&P 500", like the design's "London · ETF".
        val name = listOf(Format.place(symbol), state.displayName(symbol)).filter { it.isNotBlank() }.distinct().joinToString(" · ")
        views.setTextViewText(R.id.name, name)
        tint.text(views, R.id.name, Role.Muted)
        if (split) {
            // Half the width: no name line and a smaller price, so today's chart fits under it.
            views.setViewVisibility(R.id.name, View.GONE)
            views.setTextViewTextSize(R.id.price, TypedValue.COMPLEX_UNIT_SP, 24f)
        }
        views.setTextViewText(R.id.price, q?.let { Format.price(it.price, it.currency) } ?: "–")
        tint.text(views, R.id.price, Role.Text)
        views.setTextViewText(R.id.change, Format.percent(q?.changePercent))
        tint.text(views, R.id.change, changeRole(q?.changePercent))
        tint.changeChip(views, R.id.change, Format.direction(q?.changePercent))

        // A wide card puts today's chart beside the price; a small one puts it under, when there's room.
        val density = context.resources.displayMetrics.density
        val textHdp = (if (split) 82 else 112) + (if (header) 18 else 0)
        val sideWdp = (widthDp - 36 - 150 - 14).coerceAtLeast(0)
        val side = !compact && sideWdp >= 60
        val chartWdp = when {
            side -> sideWdp
            split -> ((widthDp - 36 - 14) / 2).coerceAtLeast(0)
            else -> (widthDp - 36).coerceAtLeast(0)
        }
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

    /** One of two tickers side by side: code, price, change, and today's chart under them when there's room. */
    private fun column(symbol: String, widthDp: Int, chartHdp: Int): RemoteViews {
        val c = RemoteViews(context.packageName, R.layout.widget_stock_column)
        val q = state.quotes[symbol]
        c.setTextViewText(R.id.col_symbol, Format.shortSymbol(symbol))
        tint.text(c, R.id.col_symbol, Role.Text)
        c.setTextViewText(R.id.col_price, q?.let { Format.price(it.price, it.currency) } ?: "–")
        // A narrow half gets a smaller price so it stays on one line.
        val priceSp = when {
            widthDp >= 120 -> 22f
            widthDp >= 90 -> 18f
            else -> 15f
        }
        c.setTextViewTextSize(R.id.col_price, TypedValue.COMPLEX_UNIT_SP, priceSp)
        tint.text(c, R.id.col_price, Role.Text)
        c.setTextViewText(R.id.col_change, Format.percent(q?.changePercent))
        tint.text(c, R.id.col_change, changeRole(q?.changePercent))
        tint.changeChip(c, R.id.col_change, Format.direction(q?.changePercent))
        val density = context.resources.displayMetrics.density
        val bmp = if (chartHdp >= 24) q?.points?.let {
            ChartBitmap.draw(
                it, q.previousClose,
                (widthDp * density).toInt().coerceAtMost(480),
                (chartHdp * density).toInt().coerceAtMost(280),
                density,
            )
        } else null
        if (bmp != null) c.setImageViewBitmap(R.id.col_chart, bmp) else c.setViewVisibility(R.id.col_chart, View.GONE)
        return c
    }

    private fun row(symbol: String, compact: Boolean = false): RemoteViews {
        val r = RemoteViews(context.packageName, if (compact) R.layout.widget_stock_row_compact else R.layout.widget_stock_row)
        val q = state.quotes[symbol]
        r.setTextViewText(R.id.row_symbol, Format.shortSymbol(symbol))
        tint.text(r, R.id.row_symbol, Role.Text)
        if (!compact) {
            r.setTextViewText(R.id.row_tag, Format.market(symbol))
            tint.text(r, R.id.row_tag, Role.Muted)
            tint.tag(r, R.id.row_tag)
        }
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
            state.quotesUpdatedAt == 0L -> parts += "Open Purr Widgets to load prices"
            !timeOnTop -> parts += "Updated · " + Format.clock(state.quotesUpdatedAt)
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

/** How a stock widget lays out one watchlist. */
internal enum class StockShape {
    Empty, Single, Pair, Split, Rows;

    companion object {
        fun of(count: Int, widthDp: Int): StockShape {
            val compact = widthDp < 200
            return when {
                count == 0 -> Empty
                // Exactly two tickers: side by side, each with its own chart, when each half has room for a price.
                count == 2 && widthDp >= 160 -> Pair
                compact || count == 1 -> Single
                // A wide widget with three or more tickers: the first big with its chart on the left, the rest listed on the right.
                widthDp >= 250 && count > 2 -> Split
                else -> Rows
            }
        }

        /** Views that only some shapes show: hidden at the start of every draw. */
        val HIDDEN_EACH_DRAW = listOf(R.id.single, R.id.split_gap, R.id.pair, R.id.rows, R.id.chart_side, R.id.empty)

        /** Containers filled per list: emptied at the start of every draw. */
        val EMPTIED_EACH_DRAW = listOf(R.id.pair, R.id.rows)
    }
}
