package com.thangkieu.purrlook.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.SearchHit
import com.thangkieu.purrlook.core.Watchlist
import com.thangkieu.purrlook.data.Stocks
import com.thangkieu.purrlook.data.Store
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun StocksScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Store.data(context).collectAsState(initial = null)
    val s = state ?: return
    var refreshing by remember { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val list = s.list(selectedId) ?: s.watchlists.first()
    var naming by remember { mutableStateOf<Watchlist?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var ordering by remember { mutableStateOf(false) }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            runCatching { Stocks.refresh(context) }
            refreshing = false
        }
    }

    fun change(f: (AppState) -> AppState) {
        scope.launch { Store.update(context, f) }
    }

    LaunchedEffect(Unit) {
        if (System.currentTimeMillis() - s.quotesUpdatedAt > 5 * 60_000) refresh()
    }

    val subtitle = when {
        s.quotesUpdatedAt > 0 -> "Delayed · updated " + Format.clock(s.quotesUpdatedAt)
        else -> "Delayed prices"
    }

    PurrScreen("Stocks", subtitle, actions = {
        if (refreshing) {
            CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
        } else {
            IconButton(onClick = { refresh() }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh prices") }
        }
    }) {

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(s.watchlists, key = { it.id }) { w ->
                Pill(selected = w.id == list.id, onClick = { selectedId = w.id }, label = { Text("${w.name} · ${w.symbols.size}") })
            }
            item(key = "new") {
                AddPill("New list") { naming = Watchlist(UUID.randomUUID().toString(), "") }
            }
        }
        Spacer(Modifier.height(6.dp))

        TickersSection(
            state = s,
            list = list,
            onRename = { naming = list },
            onDelete = if (s.watchlists.size > 1) ({ deleting = true }) else null,
            onReorderLists = if (s.watchlists.size > 1) ({ ordering = true }) else null,
            onChange = { f -> change { it.updateList(list.id, f) } },
        )

        s.stocksError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
        }

        AddTicker(list) { hit ->
            scope.launch {
                Store.update(context) { st ->
                    st.updateList(list.id) { w -> if (hit.symbol in w.symbols) w else w.copy(symbols = w.symbols + hit.symbol) }
                        .let { if (hit.name.isNotBlank()) it.copy(names = it.names + (hit.symbol to hit.name)) else it }
                }
                refresh()
            }
        }

        Section("On your home screen") {
            Hint("The Stocks widget shows one list at a time. Tap the arrows at its top right to change list. A list with one ticker shows today's chart, and so does a small widget, for the list's first ticker.")
        }
        Hint(
            "Prices come from Yahoo Finance's free feed, delayed about 15 minutes. It isn't an official service, so a ticker can stop updating now and then.",
            Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }

    naming?.let { w ->
        var name by remember(w.id) { mutableStateOf(w.name) }
        AlertDialog(
            onDismissRequest = { naming = null },
            title = { Text(if (w.name.isEmpty()) "New list" else "Rename list") },
            text = { OutlinedTextField(colors = fieldColors(), shape = FieldShape, value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text("Vietnam") }) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val clean = name.trim()
                    change { st ->
                        if (st.list(w.id) != null) st.updateList(w.id) { it.copy(name = clean) }
                        else st.copy(watchlists = st.watchlists + Watchlist(w.id, clean))
                    }
                    selectedId = w.id
                    naming = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { naming = null }) { Text("Cancel") } },
        )
    }

    if (ordering) {
        ReorderSheet(
            title = "Reorder lists",
            items = s.watchlists,
            key = { it.id },
            label = { "${it.name} · ${it.symbols.size}" },
            onReorder = { ids -> change { st -> st.copy(watchlists = ids.mapNotNull { id -> st.list(id) } + st.watchlists.filter { it.id !in ids }) } },
            onClose = { ordering = false },
        )
    }

    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete ${list.name}?") },
            text = { Text("Its ${list.symbols.size} tickers go from this list. Other lists keep theirs.") },
            confirmButton = {
                TextButton(onClick = {
                    change { st -> st.copy(watchlists = st.watchlists.filter { it.id != list.id }) }
                    selectedId = null
                    deleting = false
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun TickersSection(
    state: AppState,
    list: Watchlist,
    onRename: () -> Unit,
    onDelete: (() -> Unit)?,
    onReorderLists: (() -> Unit)?,
    onChange: ((Watchlist) -> Watchlist) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(list.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "List options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Rename list") }, onClick = { menu = false; onRename() })
                if (onReorderLists != null) {
                    DropdownMenuItem(text = { Text("Reorder lists") }, onClick = { menu = false; onReorderLists() })
                }
                if (onDelete != null) {
                    DropdownMenuItem(text = { Text("Delete list", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ListCard(Modifier.animateContentSize()) {
            if (list.symbols.isEmpty()) {
                Hint("Nothing in this list yet. Add a ticker below.", Modifier.padding(16.dp))
            } else {
                ReorderList(
                    items = list.symbols,
                    key = { it },
                    onReorder = { order -> onChange { w -> w.copy(symbols = order.filter { it in w.symbols } + w.symbols.filter { it !in order }) } },
                    onDelete = { symbol ->
                        val at = list.symbols.indexOf(symbol)
                        val id = list.id
                        onChange { it.copy(symbols = it.symbols - symbol) }
                        scope.offerUndo(snackbar, "Removed ${Format.shortSymbol(symbol)}") {
                            Store.update(context) { st ->
                                st.updateList(id) { w ->
                                    if (symbol in w.symbols) w
                                    else w.copy(symbols = w.symbols.toMutableList().apply { add(at.coerceIn(0, size), symbol) })
                                }
                            }
                        }
                        true
                    },
                ) { symbol ->
                    if (list.symbols.size == 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Single(state, symbol) }
                    } else {
                        TickerRow(state, symbol)
                    }
                }
            }
        }
        if (list.symbols.isNotEmpty()) {
            Hint(
                if (list.symbols.size > 1) "Swipe a ticker left to remove it. Hold ⋮⋮ and drag to change the order, which the widget follows."
                else "Swipe the ticker left to remove it from this list.",
                Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

/** One ticker on its own: big price and today's chart, as the widget shows it. */
@Composable
private fun Single(state: AppState, symbol: String) {
    val q = state.quotes[symbol]
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(Format.shortSymbol(symbol), style = MaterialTheme.typography.titleLarge)
            Hint(listOf(Format.market(symbol), state.displayName(symbol)).filter { it.isNotBlank() }.joinToString(" · "))
        }
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Text(q?.let { Format.price(it.price, it.currency) } ?: "–", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.width(6.dp))
        Text(q?.currency ?: "", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            Format.percent(q?.changePercent),
            style = MaterialTheme.typography.titleMedium,
            color = changeColor(Format.direction(q?.changePercent)),
            modifier = Modifier.padding(bottom = 3.dp),
        )
    }
    if ((q?.points?.size ?: 0) >= 2) {
        PriceChart(q!!.points, q.previousClose, Modifier.fillMaxWidth().height(150.dp))
        Hint("Today, every 5 minutes. The dashed line is yesterday's close.")
    } else {
        Hint("Today's chart shows once prices load.")
    }
}

@Composable
private fun TickerRow(state: AppState, symbol: String) {
    val q = state.quotes[symbol]
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(Format.shortSymbol(symbol), style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text(
                listOf(Format.market(symbol), state.displayName(symbol)).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (q != null) PriceChart(q.points, q.previousClose, Modifier.size(width = 56.dp, height = 28.dp), thin = true)
        Column(Modifier.width(96.dp), horizontalAlignment = Alignment.End) {
            Text(q?.let { Format.price(it.price, it.currency) } ?: "–", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(Format.percent(q?.changePercent), color = changeColor(Format.direction(q?.changePercent)), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AddTicker(list: Watchlist, onAdd: (SearchHit) -> Unit) {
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Add a ticker to ${list.name}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            colors = fieldColors(),
            shape = RoundedCornerShape(16.dp),
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            placeholder = { Text("Name or code, like DBS or VOO") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {}),
        )
        error?.let { Hint(it) }
        val typed = query.trim().uppercase()
        val showTyped = query.isNotBlank() && hits.none { it.symbol.equals(typed, ignoreCase = true) }
        if (hits.isNotEmpty() || showTyped) {
            ListCard {
                hits.forEachIndexed { i, hit ->
                    if (i > 0) RowDivider()
                    val added = hit.symbol in list.symbols
                    HitRow(
                        title = hit.symbol,
                        subtitle = listOf(hit.name, hit.exchange).filter { it.isNotBlank() }.joinToString(" · "),
                        added = added,
                    ) { onAdd(hit); query = "" }
                }
                if (showTyped) {
                    if (hits.isNotEmpty()) RowDivider()
                    HitRow(title = typed, subtitle = "Add as typed", added = false) {
                        onAdd(SearchHit(typed, "", Format.market(typed)))
                        query = ""
                    }
                }
            }
        }
        Hint("Type a name or code. London ends in .L, SGX in .SI and Vietnam (HOSE) in .VN, like FPT.VN. US tickers are as on IBKR, like VOO.")
    }
}

/** One search result as a Material list item: the code, the name under it and a + to add it. */
@Composable
private fun HitRow(title: String, subtitle: String, added: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
        supportingContent = if (subtitle.isNotBlank()) ({ Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) }) else null,
        trailingContent = {
            if (added) {
                Text("Added", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Icon(Icons.Filled.Add, contentDescription = "Add $title", tint = MaterialTheme.colorScheme.primary)
            }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = Modifier.clickable(enabled = !added, onClick = onClick),
    )
}

internal fun <T> List<T>.move(index: Int, by: Int): List<T> {
    val to = index + by
    if (index !in indices || to !in indices) return this
    return toMutableList().apply { add(to, removeAt(index)) }
}
