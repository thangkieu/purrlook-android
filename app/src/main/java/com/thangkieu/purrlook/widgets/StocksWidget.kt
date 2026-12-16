package com.thangkieu.purrlook.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.thangkieu.purrlook.MainActivity
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.work.Refresh

/** Stocks: one ticker when small, your watchlist when wide. */
class StocksWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = Store.get(context)
        provideContent {
            val state by Store.data(context).collectAsState(initial = first)
            StocksContent(state)
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val WIDE = DpSize(250.dp, 110.dp)
    }
}

class StocksWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StocksWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Refresh.schedule(context)
        Refresh.now(context)
    }
}

internal fun openApp(context: Context, tab: Int) =
    Intent(context, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_TAB, tab)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

@Composable
private fun StocksContent(state: AppState) {
    val context = LocalContext.current
    val wide = LocalSize.current.width >= StocksWidget.WIDE.width
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Look.background)
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(actionStartActivity(openApp(context, 0))),
    ) {
        if (state.watchlist.isEmpty()) {
            Text("Add tickers in Purrlook", style = TextStyle(color = Look.muted, fontSize = 13.sp))
            return@Column
        }
        if (wide) WideStocks(state) else SmallStock(state)
    }
}

@Composable
private fun ColumnScope.SmallStock(state: AppState) {
    val symbol = state.smallSymbol() ?: return
    val q = state.quotes[symbol]
    Text(
        Format.shortSymbol(symbol),
        style = TextStyle(color = Look.text, fontSize = 16.sp, fontWeight = FontWeight.Bold),
        maxLines = 1,
    )
    Text(
        Format.market(symbol) + (q?.currency?.takeIf { it.isNotEmpty() }?.let { " · $it" } ?: ""),
        style = TextStyle(color = Look.muted, fontSize = 12.sp),
        maxLines = 1,
    )
    Spacer(GlanceModifier.defaultWeight())
    Text(
        q?.let { Format.price(it.price, it.currency) } ?: "–",
        style = TextStyle(color = Look.text, fontSize = 24.sp, fontWeight = FontWeight.Bold),
        maxLines = 1,
    )
    Text(
        Format.percent(q?.changePercent),
        style = TextStyle(color = changeColor(q?.changePercent), fontSize = 14.sp, fontWeight = FontWeight.Medium),
        maxLines = 1,
    )
    Spacer(GlanceModifier.height(4.dp))
    Footer(state)
}

@Composable
private fun ColumnScope.WideStocks(state: AppState) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Watchlist", style = TextStyle(color = Look.text, fontSize = 15.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.defaultWeight())
        RefreshButton()
    }
    Spacer(GlanceModifier.height(4.dp))
    val rows = state.watchlist.take(if (LocalSize.current.height >= 200.dp) 9 else 4)
    rows.forEach { symbol ->
        val q = state.quotes[symbol]
        Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                Format.shortSymbol(symbol),
                style = TextStyle(color = Look.text, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                modifier = GlanceModifier.width(78.dp),
            )
            Text(
                Format.market(symbol),
                style = TextStyle(color = Look.muted, fontSize = 12.sp),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(
                q?.let { Format.price(it.price, it.currency) } ?: "–",
                style = TextStyle(color = Look.text, fontSize = 14.sp),
                maxLines = 1,
            )
            Spacer(GlanceModifier.width(10.dp))
            Text(
                Format.percent(q?.changePercent),
                style = TextStyle(color = changeColor(q?.changePercent), fontSize = 13.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                modifier = GlanceModifier.width(70.dp),
            )
        }
    }
    Spacer(GlanceModifier.defaultWeight())
    Footer(state)
}

@Composable
private fun Footer(state: AppState) {
    val text = when {
        state.stocksError != null && state.quotesUpdatedAt == 0L -> state.stocksError
        state.quotesUpdatedAt == 0L -> "Open Purrlook to load prices"
        else -> "Delayed · " + Format.clock(state.quotesUpdatedAt)
    }
    Text(text, style = TextStyle(color = Look.muted, fontSize = 11.sp), maxLines = 1)
}

@Composable
internal fun RefreshButton() {
    Box(
        modifier = GlanceModifier.size(28.dp).cornerRadius(14.dp).background(Look.chip).clickable(actionRunCallback<RefreshCallback>()),
        contentAlignment = Alignment.Center,
    ) {
        Text("↻", style = TextStyle(color = Look.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold))
    }
}

private fun changeColor(p: Double?): ColorProvider = when (Format.direction(p)) {
    1 -> Look.up
    -1 -> Look.down
    else -> Look.muted
}
