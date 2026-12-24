package com.thangkieu.purrlook.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalUncontainedCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backdrop
import com.thangkieu.purrlook.core.withBackdrop
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.GameMode
import com.thangkieu.purrlook.core.Grid
import com.thangkieu.purrlook.core.Mark
import com.thangkieu.purrlook.core.TicTacToe
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.core.WidgetStyle
import com.thangkieu.purrlook.data.Photos
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.ui.PurrlookTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** Which kind of widget the setup screen is for. */
private enum class Kind(val title: String, val pick: String) {
    Photo("Photo widget", "Album"),
    Transit("Transport", "Place"),
    Stocks("Stocks", "List"),
    TicTac("Tic-tac-toe", "Play against"),
}

/** One card in the carousel: an album, a place, a watchlist or who to play against. */
private data class Item(
    val id: String,
    val title: String,
    val caption: String,
    val lines: List<String> = emptyList(),
    val photo: String? = null,
    val pin: Boolean = false,
)

/**
 * The setup screen for the photo, transport, stock and tic-tac-toe widgets. It opens when you add one,
 * and again when you hold the widget and choose its settings. A preview on top, a carousel to pick
 * the album, place, list or opponent, and the widget's own style options.
 */
class WidgetConfigActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, resultIntent())
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider?.className.orEmpty()
        val kind = when {
            provider.endsWith("PhotoWidgetProvider") -> Kind.Photo
            provider.endsWith("StocksWidgetReceiver") -> Kind.Stocks
            provider.endsWith("TicTacWidgetReceiver") -> Kind.TicTac
            else -> Kind.Transit
        }
        val state = runCatching { runBlocking { Store.get(this@WidgetConfigActivity) } }.getOrDefault(AppState())
        val listId = StocksWidgetReceiver.listIdFor(this, widgetId)
        setContent {
            PurrlookTheme(state.themeMode.isDark(isSystemInDarkTheme())) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Setup(kind, widgetId, state, listId) { item, style, grid -> save(kind, item, style, grid) }
                }
            }
        }
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private fun save(kind: Kind, item: String?, style: WidgetStyle, grid: Grid) {
        val context = this
        lifecycleScope.launch {
            val state = Store.update(context) { st ->
                val styled = st.copy(widgetStyle = st.widgetStyle + (widgetId to style))
                when {
                    item == null -> styled
                    kind == Kind.Photo -> styled.copy(widgetAlbum = styled.widgetAlbum + (widgetId to item))
                    kind == Kind.Transit -> styled.copy(widgetPlace = styled.widgetPlace + (widgetId to item))
                    kind == Kind.TicTac -> styled.withGame(widgetId) { it.with(GameMode.valueOf(item), grid) }
                    else -> styled
                }
            }
            val manager = AppWidgetManager.getInstance(context)
            runCatching {
                when (kind) {
                    Kind.Photo -> PhotoWidgetProvider.draw(context, manager, widgetId, state)
                    Kind.Stocks -> {
                        if (item != null) StocksWidgetReceiver.show(context, widgetId, item)
                        StocksWidgetReceiver.draw(context, manager, widgetId, state)
                    }
                    Kind.Transit -> {
                        val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(widgetId)
                        TransitWidget().update(context, glanceId)
                    }
                    Kind.TicTac -> TicTacWidget().update(context, GlanceAppWidgetManager(context).getGlanceIdBy(widgetId))
                }
            }
            setResult(Activity.RESULT_OK, resultIntent())
            finish()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Setup(kind: Kind, widgetId: Int, state: AppState, listId: String?, onSave: (String?, WidgetStyle, Grid) -> Unit) {
    val currentGrid = state.gameFor(widgetId).grid
    var grid by remember { mutableStateOf(currentGrid) }
    val items = remember(grid) { itemsFor(kind, state, grid) }
    val current = when (kind) {
        Kind.Photo -> state.widgetAlbum[widgetId]
        Kind.Transit -> state.widgetPlace[widgetId]
        Kind.Stocks -> listId
        Kind.TicTac -> state.games[widgetId]?.mode?.name
    }
    var selected by remember { mutableStateOf(current?.takeIf { id -> items.any { it.id == id } } ?: items.firstOrNull()?.id) }
    var look by remember { mutableStateOf(state.lookFor(widgetId)) }
    var backdrop by remember { mutableStateOf(state.backdropFor(widgetId)) }
    var fill by remember { mutableStateOf(state.fillFor(widgetId)) }
    var auto by remember { mutableStateOf(state.autoFor(widgetId)) }
    var shuffle by remember { mutableStateOf(state.shuffleFor(widgetId)) }
    // A widget that already has settings is being changed, not added.
    val existing = widgetId in state.widgetStyle || widgetId in state.widgetAlbum || widgetId in state.widgetPlace || widgetId in state.games || listId != null
    val chosen = items.firstOrNull { it.id == selected }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        ) {
            Text(
                kind.title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = 20.dp, bottom = 16.dp),
            )
            PreviewPanel(kind, state, chosen, look, backdrop, fill, grid)

            Text(
                kind.pick,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 20.dp, bottom = 10.dp),
            )
            if (items.isEmpty()) {
                Text(
                    if (kind == Kind.Photo) "You don't have an album yet. You can add one in Purr Widgets later."
                    else "You don't have a list yet. You can add one in Purr Widgets later.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                val carousel = rememberCarouselState(initialItem = items.indexOfFirst { it.id == selected }.coerceAtLeast(0)) { items.size }
                // Every card keeps its full width, so names never get squeezed or cut; swipe for more.
                HorizontalUncontainedCarousel(
                    state = carousel,
                    // Three short names: narrower, so the third shows without swiping.
                    itemWidth = if (kind == Kind.TicTac) 128.dp else 168.dp,
                    itemSpacing = 10.dp,
                    modifier = Modifier.fillMaxWidth().height(148.dp),
                ) { i ->
                    val item = items[i]
                    val on = item.id == selected
                    val shape = RoundedCornerShape(24.dp)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .maskClip(shape)
                            .then(if (on) Modifier.maskBorder(BorderStroke(3.dp, MaterialTheme.colorScheme.primary), shape) else Modifier)
                            .clickable { selected = item.id },
                    ) {
                        CarouselCard(item, kind)
                        if (on) {
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(10.dp).size(24.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = "Chosen", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Text(
                    chosen?.let { "${it.title} · ${it.caption}" }.orEmpty() +
                        when {
                            kind == Kind.Stocks && items.size > 1 -> ". The arrows on the widget still switch lists."
                            kind == Kind.TicTac && current != null && (current != selected || grid != currentGrid) -> ". Starts a new game and clears the score."
                            else -> ""
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 16.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (kind == Kind.Photo) {
                        Choice("Fit", listOf("Fill", "Whole photo"), if (fill) 0 else 1) { fill = it == 0 }
                        Choice("Next photo", listOf("On tap", "Every 12 s"), if (auto) 1 else 0) { auto = it == 1 }
                        Choice("Order", listOf("Shuffle", "As added"), if (shuffle) 0 else 1) { shuffle = it == 0 }
                    } else {
                        if (kind == Kind.TicTac) {
                            Choice("Board", Grid.entries.map { it.label }, grid.ordinal) { grid = Grid.entries[it] }
                            if (grid == Grid.Six) {
                                Text(
                                    "Needs a 4 × 4 widget or bigger. Hold the widget on the home screen to resize it.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Choice("Look", listOf("Phone", "Light", "Dark"), look.ordinal) { look = ThemeMode.entries[it] }
                        Choice("Background", listOf("Solid", "Frosted", "See-through"), backdrop.ordinal) { backdrop = Backdrop.entries[it] }
                    }
                }
            }
        }
        Button(
            onClick = {
                val style = if (kind == Kind.Photo) {
                    state.styleFor(widgetId).copy(fill = fill, auto = auto, shuffle = shuffle)
                } else {
                    state.styleFor(widgetId).copy(look = look).withBackdrop(backdrop)
                }
                onSave(selected, style, grid)
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).height(56.dp),
        ) {
            Text(if (existing) "Save" else "Add widget", style = MaterialTheme.typography.titleMedium)
        }
    }
}

private fun itemsFor(kind: Kind, state: AppState, grid: Grid): List<Item> = when (kind) {
    Kind.Photo -> state.albums.map { Item(it.id, it.name, count(it.photos.size, "photo"), photo = it.photos.firstOrNull()) }
    Kind.Transit -> listOf(Item(AppState.NEAR_ME, "Near me", "The closest stops each time you tap ↻", pin = true)) +
        state.places.map { p -> Item(p.id, p.name, count(p.stops.size, "stop"), lines = p.stops.map { it.name }) }
    Kind.Stocks -> state.watchlists.map { w ->
        Item(w.id, w.name, count(w.symbols.size, "ticker"), lines = w.symbols.map { Format.shortSymbol(it) })
    }
    Kind.TicTac -> listOf(
        Item(GameMode.Easy.name, GameMode.Easy.label, if (grid == Grid.Six) "Misses some" else "Random moves"),
        Item(GameMode.Hard.name, GameMode.Hard.label, if (grid == Grid.Six) "Plans ahead" else "Never loses"),
        Item(GameMode.Two.name, GameMode.Two.label, "Take turns"),
    )
}

/** One choice in the carousel: a photo with its name, or an icon, the name and a count. Long names end in "…". */
@Composable
private fun CarouselCard(item: Item, kind: Kind) {
    val c = MaterialTheme.colorScheme
    if (item.photo != null) {
        val bitmap = photoBitmap(item.photo, 600)
        Box(Modifier.fillMaxSize().background(c.surfaceContainerHigh)) {
            bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xAA000000))))
            Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                Text(item.title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.caption, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        return
    }
    val fg = if (item.pin) c.onPrimaryContainer else c.onSurface
    Column(Modifier.fillMaxSize().background(if (item.pin) c.primaryContainer else c.surfaceContainerHighest).padding(14.dp)) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(if (item.pin) c.primary else c.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            val tint = if (item.pin) c.onPrimary else c.onSecondaryContainer
            when {
                item.pin -> Icon(Icons.Filled.LocationOn, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                kind == Kind.Transit -> Icon(painterResource(R.drawable.ic_bus), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                kind == Kind.TicTac -> Icon(painterResource(R.drawable.ic_mark_x), contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                else -> Icon(painterResource(R.drawable.ic_tab_stocks), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Text(item.title, style = MaterialTheme.typography.titleMedium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (item.pin) "Closest stops" else item.caption,
            style = MaterialTheme.typography.bodySmall,
            color = if (item.pin) fg else c.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Choice(label: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, text ->
                SegmentedButton(
                    selected = i == selected,
                    onClick = { onPick(i) },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                    label = { Text(text, maxLines = 1) },
                )
            }
        }
    }
}

/** The widget as it will look, on a wallpaper-like panel so See-through shows. */
@Composable
private fun PreviewPanel(kind: Kind, state: AppState, item: Item?, look: ThemeMode, backdrop: Backdrop, fill: Boolean, grid: Grid) {
    val dark = look.isDark(isSystemInDarkTheme())
    val card = cardColor(dark, if (kind == Kind.Photo) Backdrop.Solid else backdrop)
    val wallpaper = Brush.linearGradient(listOf(Color(0xFF8FB3AA), Color(0xFFDCD8CF), Color(0xFFC79F7E)))
    Box(
        Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(24.dp)).background(wallpaper),
        contentAlignment = Alignment.Center,
    ) {
        when (kind) {
            Kind.Photo -> {
                val bitmap = item?.photo?.let { photoBitmap(it, 600) }
                Box(
                    Modifier.size(118.dp).clip(RoundedCornerShape(24.dp)).background(if (fill) Role.Card.pick(dark) else Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap,
                            contentDescription = null,
                            contentScale = if (fill) ContentScale.Crop else ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text("No photos yet", color = Role.Muted.pick(dark), fontSize = 12.sp)
                    }
                }
            }
            Kind.Transit -> MockCard(card) {
                MockTitle(item?.title ?: "Transport", dark)
                val place = if (item?.id == AppState.NEAR_ME) state.nearPlace else state.places.firstOrNull { it.id == item?.id }
                val buses = place?.stops.orEmpty().flatMap { s -> state.arrivals[s.code].orEmpty().filter { it.no !in s.hidden } }.take(2)
                if (buses.isEmpty()) {
                    MockLine(if (item?.id == AppState.NEAR_ME) "Tap ↻ to show buses near you" else "Buses show here", Role.Muted.pick(dark))
                }
                val now = System.currentTimeMillis()
                buses.forEach { b ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Image(
                            painterResource(R.drawable.ic_bus),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(Role.Bus.pick(dark)),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(b.no, color = Role.Text.pick(dark), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp).width(44.dp))
                        Text(busTimes(b, now, 2), color = Role.Text.pick(dark), fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
            Kind.Stocks -> MockCard(card) {
                MockTitle(item?.title ?: "Watchlist", dark)
                val list = state.list(item?.id)
                if (list == null || list.symbols.isEmpty()) MockLine("No tickers in this list yet", Role.Muted.pick(dark))
                list?.symbols.orEmpty().take(3).forEach { sym ->
                    val q = state.quotes[sym]
                    val dir = Format.direction(q?.changePercent)
                    Row(Modifier.fillMaxWidth().padding(top = 5.dp)) {
                        Text(Format.shortSymbol(sym), color = Role.Text.pick(dark), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                        Text(q?.let { Format.price(it.price, it.currency) } ?: "–", color = Role.Text.pick(dark), fontSize = 13.sp)
                        Text(
                            Format.percent(q?.changePercent),
                            color = when (dir) { 1 -> Role.Up.pick(dark); -1 -> Role.Down.pick(dark); else -> Role.Muted.pick(dark) },
                            fontSize = 13.sp,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
            }
            Kind.TicTac -> MockGame(card, item?.id?.let { GameMode.valueOf(it) } ?: GameMode.Easy, grid, dark)
        }
    }
}

/** A game with two moves made, in the mode that is picked. */
@Composable
private fun MockGame(card: Color, mode: GameMode, grid: Grid, dark: Boolean) {
    val six = grid == Grid.Six
    val x = if (six) 14 else 4
    val o = if (six) 9 else 2
    val game = TicTacToe(mode).copy(board = List(grid.cells) { if (it == x) Mark.X else if (it == o) Mark.O else null })
    Row(
        Modifier.height(130.dp).clip(RoundedCornerShape(24.dp)).background(card).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            for (row in game.board.chunked(grid.side)) {
                Row {
                    for (mark in row) {
                        Box(
                            Modifier.size(if (six) 17.5.dp else 35.dp).padding(if (six) 1.dp else 2.dp).clip(RoundedCornerShape(if (six) 4.dp else 8.dp)).background(Role.Tag.pick(dark)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (mark != null) {
                                Image(
                                    painterResource(markIcon(mark)),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint((if (mark == Mark.X) Role.Accent else Role.Down).pick(dark)),
                                    modifier = Modifier.size(if (six) 9.dp else 18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.padding(start = 14.dp, end = 4.dp)) {
            Text(gameStatus(game), color = Role.Text.pick(dark), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(gameScore(game, short = true), color = Role.Muted.pick(dark), fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun MockCard(color: Color, content: @Composable () -> Unit) {
    Column(Modifier.width(260.dp).height(118.dp).clip(RoundedCornerShape(24.dp)).background(color).padding(horizontal = 14.dp, vertical = 12.dp)) {
        content()
    }
}

@Composable
private fun MockTitle(text: String, dark: Boolean) {
    Text(text, color = Role.Accent.pick(dark), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}

@Composable
private fun MockLine(text: String, color: Color) {
    Text(text, color = color, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun photoBitmap(name: String, side: Int): ImageBitmap? {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, name) {
        value = withContext(Dispatchers.IO) { runCatching { Photos.load(context, name, side)?.asImageBitmap() }.getOrNull() }
    }
    return bitmap
}

private fun count(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
