package com.thangkieu.purrlook.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Check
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
    var adding by remember { mutableStateOf(false) }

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

    val count = if (list.symbols.size == 1) "1 ticker" else "${list.symbols.size} tickers"
    val subtitle = if (s.quotesUpdatedAt > 0) "$count · Updated " + Format.clock(s.quotesUpdatedAt) else count

    // As drafted: the list's name is the title; tap it to switch list, rename it or delete it. The round +
    // beside the settings button makes a new list. Pull down to refresh the prices.
    PurrScreen(
        list.name,
        subtitle,
        titleMenu = { close ->
            Text(
                "YOUR LISTS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            )
            s.watchlists.forEach { w ->
                DropdownMenuItem(
                    text = { Text(w.name, fontWeight = if (w.id == list.id) FontWeight.SemiBold else null) },
                    trailingIcon = if (w.id == list.id) ({ Icon(Icons.Filled.Check, contentDescription = "Showing", tint = MaterialTheme.colorScheme.primary) }) else null,
                    onClick = { close(); selectedId = w.id },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            DropdownMenuItem(
                text = { Text("Rename ${list.name}") },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                onClick = { close(); naming = list },
            )
            if (s.watchlists.size > 1) {
                DropdownMenuItem(
                    text = { Text("Delete ${list.name}", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { close(); deleting = true },
                )
            }
        },
        actions = { AddButton("New list") { naming = Watchlist(UUID.randomUUID().toString(), "") } },
        refreshing = refreshing,
        onPullRefresh = { refresh() },
    ) {
        TickerCards(state = s, list = list, onChange = { f -> change { it.updateList(list.id, f) } })
        AddCard("Add a ticker") { adding = true }

        s.stocksError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 6.dp))
        }
        Hint("Free prices, about 15 minutes behind. Hold a card to move it, swipe left for Delete.", Modifier.padding(horizontal = 6.dp))
    }

    naming?.let { w ->
        NameSheet(
            title = if (w.name.isEmpty()) "New list" else "Rename list",
            initial = w.name,
            placeholder = "Vietnam",
            onSave = { clean ->
                change { st ->
                    if (st.list(w.id) != null) st.updateList(w.id) { it.copy(name = clean) }
                    else st.copy(watchlists = st.watchlists + Watchlist(w.id, clean))
                }
                selectedId = w.id
            },
            onClose = { naming = null },
        )
    }

    if (adding) {
        AddTickerSheet(list, onClose = { adding = false }) { hit ->
            scope.launch {
                Store.update(context) { st ->
                    st.updateList(list.id) { w -> if (hit.symbol in w.symbols) w else w.copy(symbols = w.symbols + hit.symbol) }
                        .let { if (hit.name.isNotBlank()) it.copy(names = it.names + (hit.symbol to hit.name)) else it }
                }
                refresh()
            }
        }
    }

    if (deleting) {
        ConfirmSheet(
            title = "Delete ${list.name}?",
            text = "Its ${list.symbols.size} tickers go from this list. Other lists keep theirs.",
            confirm = "Delete",
            onConfirm = {
                change { st -> st.copy(watchlists = st.watchlists.filter { it.id != list.id }) }
                selectedId = null
            },
            onClose = { deleting = false },
        )
    }
}

/** The list's tickers as pastel cards: hold one to move it, swipe it left to remove it (with Undo). */
@Composable
private fun TickerCards(state: AppState, list: Watchlist, onChange: ((Watchlist) -> Watchlist) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    if (list.symbols.isEmpty()) return
    ReorderList(
        items = list.symbols,
        key = { it },
        cards = true,
        cardColor = { pastel(it) },
        onReorder = { order -> onChange { w -> w.copy(symbols = order.filter { it in w.symbols } + w.symbols.filter { it !in order }) } },
        onDelete = { symbol ->
            onChange { it.copy(symbols = it.symbols - symbol) }
            true
        },
        confirm = { symbol -> "Remove ${Format.shortSymbol(symbol)}?" to "It goes from ${list.name} and its widgets. Your other lists keep it." },
        // A price that changed flashes its card green or rust once, as drafted.
        cardTint = { symbol, base ->
            val q = state.quotes[symbol]
            val flash = rememberFlash(q?.price)
            val to = changeColor(Format.direction(q?.changePercent)).copy(alpha = 0.35f)
            if (flash > 0f) androidx.compose.ui.graphics.lerp(base, to.compositeOver(base), flash) else base
        },
    ) { symbol ->
        if (list.symbols.size == 1) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Single(state, symbol) }
        } else {
            TickerRow(state, symbol)
        }
    }
}

/** One ticker on its own: big price and today's chart, as the widget shows it. */
@Composable
private fun Single(state: AppState, symbol: String) {
    val q = state.quotes[symbol]
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(Format.shortSymbol(symbol), style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold))
            Text(
                listOf(state.displayName(symbol), Format.market(symbol)).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Row(verticalAlignment = Alignment.Bottom) {
        RollingText(q?.let { Format.price(it.price, it.currency) } ?: "–", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(6.dp))
        Text(q?.currency ?: "", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.padding(bottom = 4.dp)) { ChangeChip(q?.changePercent) }
    }
    if ((q?.points?.size ?: 0) >= 2) {
        PriceChart(q!!.points, q.previousClose, Modifier.fillMaxWidth().height(150.dp))
        Hint("Today, every 5 minutes. The dashed line is yesterday's close.")
    } else {
        Hint("Today's chart shows once prices load.")
    }
}

/** One ticker card as drafted: code and name, today's line, then the price and a chip with the change. */
@Composable
private fun TickerRow(state: AppState, symbol: String) {
    val q = state.quotes[symbol]
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(Format.shortSymbol(symbol), style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold), color = c.onSurface, maxLines = 1)
            Text(
                state.displayName(symbol).ifBlank { Format.market(symbol) },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (q != null) PriceChart(q.points, q.previousClose, Modifier.size(width = 84.dp, height = 30.dp), thin = true)
        Column(Modifier.widthIn(min = 86.dp), horizontalAlignment = Alignment.End) {
            RollingText(
                q?.let { Format.price(it.price, it.currency) } ?: "–",
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold),
                color = c.onSurface,
            )
            ChangeChip(q?.changePercent)
        }
    }
}

/** A price that rolls up to its new number when it changes, as drafted. */
@Composable
private fun RollingText(text: String, style: androidx.compose.ui.text.TextStyle, color: androidx.compose.ui.graphics.Color) {
    androidx.compose.animation.AnimatedContent(
        text,
        transitionSpec = {
            (androidx.compose.animation.slideInVertically(tween(280)) { it } + androidx.compose.animation.fadeIn(tween(280))) togetherWith
                (androidx.compose.animation.slideOutVertically(tween(280)) { -it } + androidx.compose.animation.fadeOut(tween(200)))
        },
        label = "price",
    ) { t -> Text(t, style = style, color = color, maxLines = 1) }
}

/** "▲ 0.52%" on a small white chip, green when up and rust when down. */
@Composable
private fun ChangeChip(percent: Double?) {
    Text(
        Format.percent(percent),
        style = MaterialTheme.typography.labelMedium,
        color = changeColor(Format.direction(percent)),
        maxLines = 1,
        modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(horizontal = 8.dp, vertical = 1.dp),
    )
}

/** Search Yahoo for a ticker and tap it to add it to [list]: a bottom sheet with the keyboard up. */
@Composable
private fun AddTickerSheet(list: Watchlist, onClose: () -> Unit, onAdd: (SearchHit) -> Unit) {
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(query) {
        error = null
        if (query.isBlank()) {
            hits = emptyList()
            return@LaunchedEffect
        }
        delay(400)
        searching = true
        hits = try {
            Stocks.search(query)
        } catch (e: Exception) {
            error = "Couldn't search right now"
            emptyList()
        }
        searching = false
    }
    // The sheet stays open after each add, so you can add several in a row; Done or a swipe down closes it.
    var justAdded by remember { mutableStateOf(listOf<String>()) }
    val add: (SearchHit) -> Unit = { hit ->
        onAdd(hit)
        justAdded = justAdded + hit.symbol
        query = ""
        runCatching { focus.requestFocus() }
    }
    PurrSheet("Add to ${list.name}", onClose) { close ->
        OutlinedTextField(
            colors = fieldColors(),
            shape = FieldShape,
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).focusRequester(focus),
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            placeholder = { Text("Name or code, like DBS or VOO") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {}),
        )
        if (searching) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Hint(it) }
        val typed = query.trim().uppercase()
        val showTyped = query.isNotBlank() && hits.none { it.symbol.equals(typed, ignoreCase = true) }
        if (hits.isNotEmpty() || showTyped) {
            ListCard {
                hits.forEachIndexed { i, hit ->
                    if (i > 0) RowDivider()
                    val added = hit.symbol in list.symbols || hit.symbol in justAdded
                    HitRow(
                        title = hit.symbol,
                        subtitle = listOf(hit.name, hit.exchange).filter { it.isNotBlank() }.joinToString(" · "),
                        added = added,
                    ) { add(hit) }
                }
                if (showTyped) {
                    if (hits.isNotEmpty()) RowDivider()
                    HitRow(title = typed, subtitle = "Add as typed", added = typed in list.symbols || typed in justAdded) {
                        add(SearchHit(typed, "", Format.market(typed)))
                    }
                }
            }
        }
        if (justAdded.isNotEmpty()) {
            Hint("Added " + justAdded.joinToString(", ") { Format.shortSymbol(it) } + ". Search for another, or tap Done.")
        }
        Hint("London ends in .L, SGX in .SI and Vietnam (HOSE) in .VN, like FPT.VN. US tickers are as on IBKR, like VOO.")
        if (justAdded.isNotEmpty()) SheetButton("Done", onClick = close)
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
