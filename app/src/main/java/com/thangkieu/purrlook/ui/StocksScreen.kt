package com.thangkieu.purrlook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.SearchHit
import com.thangkieu.purrlook.data.Stocks
import com.thangkieu.purrlook.data.Store
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StocksScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Store.data(context).collectAsState(initial = null)
    val s = state ?: return
    var refreshing by remember { mutableStateOf(false) }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            runCatching { Stocks.refresh(context) }
            refreshing = false
        }
    }

    LaunchedEffect(Unit) {
        if (System.currentTimeMillis() - s.quotesUpdatedAt > 5 * 60_000) refresh()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("Stocks") {
            if (refreshing) {
                CircularProgressIndicator(Modifier.padding(12.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = { refresh() }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh prices") }
            }
        }
        AddTicker(s) { hit ->
            scope.launch {
                Store.update(context) { st ->
                    if (hit.symbol in st.watchlist) st
                    else st.copy(watchlist = st.watchlist + hit.symbol, names = st.names + (hit.symbol to hit.name))
                }
                refresh()
            }
        }
        Watchlist(s, onChange = { change -> scope.launch { Store.update(context, change) } })
        if (s.watchlist.isNotEmpty()) {
            Section("Small widget shows") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.watchlist.forEach { symbol ->
                        FilterChip(
                            selected = s.smallSymbol() == symbol,
                            onClick = { scope.launch { Store.update(context) { it.copy(smallTicker = symbol) } } },
                            label = { Text(Format.shortSymbol(symbol)) },
                        )
                    }
                }
                Hint("Stretch the widget on your home screen and it shows the whole list.")
            }
        }
        Hint(
            "Prices come from Yahoo Finance's free feed, delayed about 15 minutes. It isn't an official service, so a ticker can stop updating now and then.",
            Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun AddTicker(state: AppState, onAdd: (SearchHit) -> Unit) {
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) {
        error = null
        if (query.isBlank()) {
            hits = emptyList()
            return@LaunchedEffect
        }
        delay(400)
        hits = try {
            Stocks.search(query)
        } catch (e: Exception) {
            error = "Couldn't search right now"
            emptyList()
        }
    }
    Section("Add a ticker") {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Name or code, like DBS or VOO") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {}),
        )
        error?.let { Hint(it) }
        hits.forEach { hit ->
            val added = hit.symbol in state.watchlist
            Row(
                Modifier.fillMaxWidth().clickable(enabled = !added) { onAdd(hit); query = "" }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(hit.symbol, fontWeight = FontWeight.Bold)
                    Hint(listOf(hit.name, hit.exchange).filter { it.isNotBlank() }.joinToString(" · "))
                }
                Text(if (added) "Added" else "Add", color = MaterialTheme.colorScheme.primary)
            }
        }
        if (query.isNotBlank() && hits.none { it.symbol.equals(query.trim(), ignoreCase = true) }) {
            TextButton(onClick = {
                val symbol = query.trim().uppercase()
                onAdd(SearchHit(symbol, "", Format.market(symbol)))
                query = ""
            }) { Text("Add “${query.trim().uppercase()}” as typed") }
        }
        Hint("London tickers end in .L, SGX in .SI and Vietnam (HOSE) in .VN, like FPT.VN. US tickers are as on IBKR, like VOO.")
    }
}

@Composable
private fun Watchlist(state: AppState, onChange: ((AppState) -> AppState) -> Unit) {
    Section("Your tickers") {
        if (state.watchlist.isEmpty()) Hint("Nothing yet. Add a ticker above.")
        state.watchlist.forEachIndexed { i, symbol ->
            val q = state.quotes[symbol]
            if (i > 0) HorizontalDivider()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Format.shortSymbol(symbol), fontWeight = FontWeight.Bold)
                    Hint(listOf(Format.market(symbol), state.displayName(symbol)).filter { it.isNotBlank() }.joinToString(" · "), )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(q?.let { Format.price(it.price, it.currency) + " " + it.currency } ?: "–")
                    Text(Format.percent(q?.changePercent), color = changeColor(Format.direction(q?.changePercent)), style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { onChange { it.copy(watchlist = it.watchlist.move(i, -1)) } }, enabled = i > 0) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move ${Format.shortSymbol(symbol)} up")
                }
                IconButton(onClick = { onChange { it.copy(watchlist = it.watchlist.move(i, 1)) } }, enabled = i < state.watchlist.size - 1) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move ${Format.shortSymbol(symbol)} down")
                }
                IconButton(onClick = { onChange { st -> st.copy(watchlist = st.watchlist - symbol, quotes = st.quotes - symbol) } }) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove ${Format.shortSymbol(symbol)}")
                }
            }
        }
        when {
            state.stocksError != null -> Text(state.stocksError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            state.quotesUpdatedAt > 0 -> Hint("Delayed · updated " + Format.clock(state.quotesUpdatedAt))
        }
    }
}

internal fun <T> List<T>.move(index: Int, by: Int): List<T> {
    val to = index + by
    if (index !in indices || to !in indices) return this
    return toMutableList().apply { add(to, removeAt(index)) }
}
