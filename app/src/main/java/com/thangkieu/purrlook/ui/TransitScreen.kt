package com.thangkieu.purrlook.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.CheckCircle
import com.thangkieu.purrlook.R
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Favs
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.Geo
import com.thangkieu.purrlook.core.Lta
import com.thangkieu.purrlook.core.Place
import com.thangkieu.purrlook.core.Stop
import com.thangkieu.purrlook.data.Here
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.data.Transit
import com.thangkieu.purrlook.work.Kind
import com.thangkieu.purrlook.work.Refresh
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransitScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Store.data(context).collectAsState(initial = null)
    val s = state ?: return
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val place = s.places.firstOrNull { it.id == selectedId } ?: s.places.firstOrNull()
    var naming by remember { mutableStateOf<Place?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            runCatching { Transit.refresh(context) }
            refreshing = false
        }
    }

    fun updatePlace(change: (Place) -> Place) {
        val id = place?.id ?: return
        scope.launch { Store.update(context) { st -> st.copy(places = st.places.map { if (it.id == id) change(it) else it }) } }
    }

    LaunchedEffect(place?.id, s.ltaKey.isNotBlank()) {
        if (s.ltaKey.isNotBlank() && place != null && System.currentTimeMillis() - s.transitUpdatedAt > 60_000) refresh()
    }

    var lines by remember { mutableStateOf(false) }
    var addingStop by remember { mutableStateOf(false) }
    var editingStop by remember { mutableStateOf<String?>(null) }
    var keyOpen by remember { mutableStateOf(false) }

    // As drafted: the place's name is the title (tap it to rename or delete), a round ↻, the place
    // pills with Near me, a white card per stop with its next buses, then the MRT line card.
    PurrScreen(
        place?.name ?: "Transport",
        when {
            place == null -> "Next buses"
            s.transitUpdatedAt > 0 -> "Next buses · Updated " + Format.clock(s.transitUpdatedAt)
            else -> "Next buses"
        },
        titleMenu = if (place == null) null else ({ close ->
            DropdownMenuItem(text = { Text("Rename place") }, onClick = { close(); naming = place })
            DropdownMenuItem(text = { Text("Delete place", color = MaterialTheme.colorScheme.error) }, onClick = { close(); deleting = true })
        }),
        actions = {
            RoundAction("Refresh buses", painterResource(R.drawable.ic_refresh), busy = refreshing, enabled = s.ltaKey.isNotBlank()) { refresh() }
        },
    ) {
        if (s.ltaKey.isBlank()) KeyCard { keyOpen = true }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReorderChips(
                items = s.places,
                key = { it.id },
                modifier = Modifier.weight(1f, fill = false),
                onReorder = { ids ->
                    scope.launch {
                        Store.update(context) { st -> st.copy(places = ids.mapNotNull { id -> st.places.firstOrNull { it.id == id } } + st.places.filter { it.id !in ids }) }
                    }
                },
                trailing = {
                    NearMePill(enabled = s.ltaKey.isNotBlank()) {
                        context.startActivity(
                            android.content.Intent(context, com.thangkieu.purrlook.widgets.NearbyActivity::class.java)
                                .putExtra(com.thangkieu.purrlook.widgets.NearbyActivity.EXTRA_PLACE, place?.id),
                        )
                    }
                    AddPill("New place") { naming = Place(UUID.randomUUID().toString(), "") }
                },
            ) { p ->
                Pill(selected = p.id == place?.id, onClick = { selectedId = p.id }, label = { Text(p.name) })
            }
        }
        if (place == null) {
            Hint("Add a place, like Home or Office, then pick its bus stops.", Modifier.padding(horizontal = 6.dp))
        } else {
            StopCards(s, place, onEdit = { editingStop = it }, onChange = ::updatePlace)
            AddCard("Add a bus stop") { addingStop = true }
            LineCard(s, place) { lines = true }
            if (place.stops.isNotEmpty()) {
                Hint("Tap a stop's name to pick its buses, and a bus to highlight it. Hold a stop to move it, swipe left to remove.", Modifier.padding(horizontal = 6.dp))
            }
            s.transitError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 6.dp)) }
        }
    }

    if (keyOpen) {
        PurrSheet(
            "LTA DataMall key",
            onClose = { keyOpen = false },
            subtitle = "Bus times and train alerts come from LTA DataMall. It needs a free key, which LTA emails you after you sign up at datamall.lta.gov.sg. The key stays on this phone.",
        ) { close -> KeyEditor(s, onSaved = close) }
    }
    if (place != null) {
        editingStop?.let { code ->
            place.stops.firstOrNull { it.code == code }?.let { stop -> StopSheet(s, stop, ::updatePlace, onClose = { editingStop = null }) }
        }
        if (addingStop) AddStopSheet(s, place, ::updatePlace, onClose = { addingStop = false })
        if (lines) {
            PurrSheet("MRT line alerts", onClose = { lines = false }, subtitle = "Pick the lines you take from ${place.name}. A disruption on one of them shows here and on the widget.") { close ->
                LinePicker(place, onChange = ::updatePlace)
                Note("LTA doesn't publish live train arrival times, so this shows line alerts only. Bus times are live.")
                SheetButton("Done", onClick = close)
            }
        }
    }

    naming?.let { p ->
        NameSheet(
            title = if (p.name.isEmpty()) "New place" else "Rename place",
            initial = p.name,
            placeholder = "Jurong East",
            onSave = { clean ->
                scope.launch {
                    Store.update(context) { st ->
                        if (st.places.any { it.id == p.id }) st.copy(places = st.places.map { if (it.id == p.id) it.copy(name = clean) else it })
                        else st.copy(places = st.places + p.copy(name = clean))
                    }
                }
                selectedId = p.id
            },
            onClose = { naming = null },
        )
    }

    if (deleting && place != null) {
        ConfirmSheet(
            title = "Delete ${place.name}?",
            text = "Its ${place.stops.size} bus stops go with it. Widgets showing it switch to your first place.",
            confirm = "Delete",
            onConfirm = {
                scope.launch {
                    Store.update(context) { st ->
                        st.copy(places = st.places.filter { it.id != place.id }, widgetPlace = st.widgetPlace.filterValues { it != place.id })
                    }
                }
                selectedId = null
            },
            onClose = { deleting = false },
        )
    }
}

/** Shown until a key is saved: a sage card that opens the key sheet. Later the key lives in Settings. */
@Composable
private fun KeyCard(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(pastel(0)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text("Add your LTA DataMall key", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold))
            Text("Bus times and train alerts need a free key.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("Add ›", style = MaterialTheme.typography.labelLarge, color = rust())
    }
}

/** Near me as drafted: a soft green pill with a pin, which opens the buses at the stops around you. */
@Composable
private fun NearMePill(enabled: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .heightIn(min = 38.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(c.primaryContainer)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_pin), contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Near me", style = MaterialTheme.typography.labelLarge, color = c.primary)
    }
}

/** The key box and its check-and-save button. Settings uses it too. */
@Composable
internal fun KeyEditor(s: AppState, onSaved: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember(s.ltaKey) { mutableStateOf(s.ltaKey) }
    var shown by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    OutlinedTextField(colors = fieldColors(), shape = FieldShape,
        value = draft,
        onValueChange = { draft = it.trim(); result = null },
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        singleLine = true,
        placeholder = { Text("Paste your AccountKey") },
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = { TextButton(onClick = { shown = !shown }) { Text(if (shown) "Hide" else "Show") } },
    )
    result?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
    Row {
        Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = draft.isNotBlank() && !checking && draft != s.ltaKey, onClick = {
            checking = true
            scope.launch {
                val ok = Transit.checkKey(draft)
                if (ok) Store.update(context) { it.copy(ltaKey = draft, transitError = null) }
                result = if (ok) null else "LTA didn't accept this key, or there's no connection"
                checking = false
                if (ok) {
                    // The sheet closes now, so the first bus times load in the background.
                    Refresh.now(context, Kind.Buses)
                    onSaved()
                }
            }
        }) { Text(if (checking) "Checking…" else "Check and save") }
    }
}

/** The bus numbers a stop shows on the widget, as one line of text. */
private fun shownBuses(s: AppState, stop: Stop): String {
    val known = s.arrivals[stop.code].orEmpty().map { it.no }
    val shown = known.filter { it !in stop.hidden }
    return when {
        known.isEmpty() && stop.hidden.isEmpty() -> "All buses"
        known.isEmpty() -> "All buses except " + stop.hidden.joinToString(", ")
        shown.isEmpty() -> "No buses picked"
        shown.size == known.size -> "All buses: " + shown.joinToString(", ")
        else -> shown.joinToString(", ")
    }
}

/**
 * Each stop as a white card, as drafted: its name and code, then its buses with hearts and times.
 * Tap the name to pick the stop's buses, tap a bus to highlight it, hold a card to move it and
 * swipe it left to remove it (with Undo).
 */
@Composable
private fun StopCards(s: AppState, place: Place, onEdit: (String) -> Unit, onChange: ((Place) -> Place) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // The row you tapped, as stop code|bus number. Tap it again to clear.
    var marked by rememberSaveable(place.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            now = System.currentTimeMillis()
        }
    }
    if (place.stops.isEmpty()) return
    ReorderList(
        items = place.stops,
        key = { it.code },
        cards = true,
        cardPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 8.dp),
        onReorder = { order -> onChange { p -> p.copy(stops = order.mapNotNull { c -> p.stops.firstOrNull { it.code == c } } + p.stops.filter { it.code !in order }) } },
        onDelete = { stop ->
            val at = place.stops.indexOfFirst { it.code == stop.code }
            val id = place.id
            onChange { p -> p.copy(stops = p.stops.filter { it.code != stop.code }) }
            scope.offerUndo(snackbar, "Removed ${stop.name}") {
                Store.update(context) { st ->
                    st.copy(places = st.places.map { p ->
                        if (p.id != id || p.stops.any { it.code == stop.code }) p
                        else p.copy(stops = p.stops.toMutableList().apply { add(at.coerceIn(0, size), stop) })
                    })
                }
            }
            true
        },
    ) { stop ->
        Column {
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Pick buses for ${stop.name}") { onEdit(stop.code) }
                    .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    stop.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(8.dp))
                Text(stop.code, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp))
            }
            val services = Favs.order(s.arrivals[stop.code].orEmpty().filter { it.no !in stop.hidden }, s.favBuses)
            if (services.isEmpty()) {
                Hint(if (s.transitUpdatedAt == 0L) "Not loaded yet" else "No buses right now", Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
            }
            services.forEach { bus ->
                val key = Favs.rowKey(stop.code, bus.no)
                BusLine(
                    bus = bus,
                    now = now,
                    fav = bus.no in s.favBuses,
                    onFav = { scope.launch { Store.update(context) { st -> st.copy(favBuses = Favs.toggle(st.favBuses, bus.no)) } } },
                    marked = marked == key,
                    onTap = { marked = if (marked == key) null else key },
                    timeWidth = 60.dp,
                    numberStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                    timeStyle = MaterialTheme.typography.bodyLarge,
                    laterColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The MRT card as drafted: a sage card that says whether your lines are running; tap it to pick lines. */
@Composable
private fun LineCard(s: AppState, place: Place, onClick: () -> Unit) {
    val hit = Lta.affects(s.lineStatus, place.lines)
    val text = when {
        place.lines.isEmpty() -> "Pick the MRT lines you take to see their alerts here."
        hit.isNotEmpty() -> "Disrupted: " + hit.joinToString(", ") { Lta.LINES[it] ?: it }
        s.lineStatus == null -> "Line alerts show once LTA has answered."
        place.lines.size == 1 -> "${Lta.LINES[place.lines.first()] ?: place.lines.first()} is running normally."
        else -> "All your MRT lines are running normally."
    }
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(if (hit.isNotEmpty()) pastel(4) else pastel(0)).clickable(onClickLabel = "Pick MRT lines", onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(painterResource(R.drawable.ic_tab_transit), contentDescription = null, tint = if (hit.isNotEmpty()) rust() else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = if (hit.isNotEmpty()) rust() else MaterialTheme.colorScheme.onSurface, fontWeight = if (hit.isNotEmpty()) FontWeight.SemiBold else null)
            if (hit.isNotEmpty()) s.lineStatus?.message?.takeIf { it.isNotBlank() }?.let { Hint(it) }
        }
    }
}

/** Pick which buses a stop shows: a bottom sheet of bus numbers to tick. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun StopSheet(s: AppState, stop: Stop, onChange: ((Place) -> Place) -> Unit, onClose: () -> Unit) {
    val services = s.arrivals[stop.code].orEmpty().map { it.no }.union(stop.hidden).toList()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stop.name, style = MaterialTheme.typography.titleLarge)
            Hint("Stop ${stop.code} · ${stop.road}")
            if (services.isEmpty()) {
                Hint("The bus numbers show here once bus times have loaded. Until then the widget shows every bus.")
            } else {
                Text("Buses on the widget", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    services.forEach { no ->
                        val hidden = no in stop.hidden
                        Pill(
                            selected = !hidden,
                            onClick = {
                                onChange { p ->
                                    p.copy(stops = p.stops.map {
                                        if (it.code != stop.code) it
                                        else it.copy(hidden = if (hidden) it.hidden - no else it.hidden + no)
                                    })
                                }
                            },
                            label = { Text(no) },
                            small = true,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        onChange { p -> p.copy(stops = p.stops.map { if (it.code == stop.code) it.copy(hidden = emptyList()) else it }) }
                    }) { Text("Show all") }
                    OutlinedButton(onClick = {
                        onChange { p -> p.copy(stops = p.stops.map { if (it.code == stop.code) it.copy(hidden = services) else it }) }
                    }) { Text("Hide all") }
                }
            }
            Button(
                onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { onClose() } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Done") }
        }
    }
}

/** Find a stop near you or search by name or code, then tap it to add it. A full-height bottom sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddStopSheet(s: AppState, place: Place, onChange: ((Place) -> Place) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var allStops by remember { mutableStateOf<List<Stop>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var nearby by remember { mutableStateOf<List<Pair<Stop, Int>>>(emptyList()) }

    fun close() {
        scope.launch { sheet.hide() }.invokeOnCompletion { onClose() }
    }

    suspend fun stops(): List<Stop>? {
        allStops?.let { return it }
        if (s.ltaKey.isBlank()) {
            message = "Save your LTA key first"
            return null
        }
        loading = true
        val list = runCatching { Transit.busStops(context, s.ltaKey) }.getOrNull()
        loading = false
        if (list.isNullOrEmpty()) message = "Couldn't load the bus stop list from LTA"
        allStops = list?.takeIf { it.isNotEmpty() }
        return allStops
    }

    fun findNearby() {
        scope.launch {
            val list = stops() ?: return@launch
            locating = true
            val here = Here.now(context)
            locating = false
            if (here == null) message = "Couldn't get your location. Search by stop name or code instead."
            else nearby = Geo.nearest(list, here.latitude, here.longitude)
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) findNearby() else message = "Location is off for Purrlook, so search by stop name or code instead"
    }

    LaunchedEffect(query) {
        if (query.isNotBlank()) {
            delay(300)
            stops()
        }
    }

    ScrollSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            Modifier.fillMaxWidth().sheetScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Add a bus stop", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 8.dp))
            OutlinedTextField(
                colors = fieldColors(),
                shape = FieldShape,
                value = query,
                onValueChange = { query = it; nearby = emptyList() },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Stop name or 5-digit code") },
            )
            FilledTonalButton(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                onClick = {
                    message = null
                    query = ""
                    if (Here.allowed(context)) findNearby() else permission.launch(Here.permissions)
                },
            ) {
                Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Find stops near me")
            }
            if (loading || locating) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (loading) Hint("Getting the bus stop list from LTA…", Modifier.padding(horizontal = 8.dp))
            message?.let { Hint(it, Modifier.padding(horizontal = 8.dp)) }
            val results: List<Pair<Stop, Int?>> =
                if (query.isNotBlank()) Geo.search(allStops.orEmpty(), query).map { it to null }
                else nearby.map { it.first to it.second }
            if (results.isNotEmpty()) {
                ListCard {
                    results.forEachIndexed { i, (stop, metres) ->
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        val added = place.stops.any { it.code == stop.code }
                        ListItem(
                            headlineContent = { Text(stop.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(listOfNotNull(stop.code, stop.road, metres?.let { "$it m" }).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingContent = {
                                if (added) Text("Added", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                else Icon(Icons.Filled.Add, contentDescription = "Add ${stop.name}", tint = MaterialTheme.colorScheme.primary)
                            },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                            modifier = Modifier.clickable(enabled = !added) {
                                onChange { p -> p.copy(stops = p.stops + stop) }
                                close()
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinePicker(place: Place, onChange: ((Place) -> Place) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Lta.LINES.forEach { (code, name) ->
            val on = code in place.lines
            Pill(
                selected = on,
                onClick = { onChange { p -> p.copy(lines = if (on) p.lines - code else p.lines + code) } },
                label = { Text(name) },
                small = true,
            )
        }
    }
}
