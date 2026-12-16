package com.thangkieu.purrlook.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.Geo
import com.thangkieu.purrlook.core.Lta
import com.thangkieu.purrlook.core.Place
import com.thangkieu.purrlook.core.Stop
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.data.Transit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.UUID
import kotlin.coroutines.resume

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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("Trains and buses") {
            if (refreshing) {
                CircularProgressIndicator(Modifier.padding(12.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = { refresh() }, enabled = s.ltaKey.isNotBlank()) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh buses") }
            }
        }
        KeySection(s)
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Places", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                s.places.forEach { p ->
                    Pill(selected = p.id == place?.id, onClick = { selectedId = p.id }, label = { Text(p.name) })
                }
                AddPill("New place") { naming = Place(UUID.randomUUID().toString(), "") }
                if (place != null) ChipMenu("place", onRename = { naming = place }, onDelete = { deleting = true })
            }
            if (place == null) Hint("Add a place, like Home or Office, then pick its bus stops.")
            if (place != null) {
                Hint("Each trains and buses widget can show its own place. Hold the widget and choose its settings to switch.")
            }
        }
        if (place != null) {
            StopsSection(s, place, onChange = ::updatePlace)
            LinesSection(place, onChange = ::updatePlace)
            LivePreview(s, place)
        }
    }

    naming?.let { p ->
        var name by remember(p.id) { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { naming = null },
            title = { Text(if (p.name.isEmpty()) "New place" else "Rename place") },
            text = { OutlinedTextField(colors = fieldColors(), shape = FieldShape, value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text("Jurong East") }) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val clean = name.trim()
                    scope.launch {
                        Store.update(context) { st ->
                            if (st.places.any { it.id == p.id }) st.copy(places = st.places.map { if (it.id == p.id) it.copy(name = clean) else it })
                            else st.copy(places = st.places + p.copy(name = clean))
                        }
                    }
                    selectedId = p.id
                    naming = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { naming = null }) { Text("Cancel") } },
        )
    }

    if (deleting && place != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete ${place.name}?") },
            text = { Text("Widgets showing it switch to your first place.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        Store.update(context) { st ->
                            st.copy(places = st.places.filter { it.id != place.id }, widgetPlace = st.widgetPlace.filterValues { it != place.id })
                        }
                    }
                    selectedId = null
                    deleting = false
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun KeySection(s: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember(s.ltaKey) { mutableStateOf(s.ltaKey) }
    var shown by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    Section("LTA DataMall key") {
        Hint("Bus times and train alerts come from LTA DataMall. It needs a free key, which LTA emails you after you sign up at datamall.lta.gov.sg. The key stays on this phone.")
        OutlinedTextField(colors = fieldColors(), shape = FieldShape,
            value = draft,
            onValueChange = { draft = it.trim(); result = null },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Paste your AccountKey") },
            visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = { TextButton(onClick = { shown = !shown }) { Text(if (shown) "Hide" else "Show") } },
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = draft.isNotBlank() && !checking && (draft != s.ltaKey || result == null), onClick = {
                checking = true
                scope.launch {
                    val ok = Transit.checkKey(draft)
                    if (ok) Store.update(context) { it.copy(ltaKey = draft, transitError = null) }
                    result = if (ok) "Key works" else "LTA didn't accept this key, or there's no connection"
                    checking = false
                    if (ok) Transit.refresh(context)
                }
            }) { Text(if (checking) "Checking…" else "Check and save") }
            result?.let { Hint(it) }
        }
        if (s.ltaKey.isNotBlank() && result == null) Hint("A key is saved.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StopsSection(s: AppState, place: Place, onChange: ((Place) -> Place) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var allStops by remember { mutableStateOf<List<Stop>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var nearby by remember { mutableStateOf<List<Pair<Stop, Int>>>(emptyList()) }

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

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            message = "Location is off for Purrlook, so search by stop name or code instead"
        } else {
            scope.launch {
                val list = stops() ?: return@launch
                val here = currentLocation(context)
                if (here == null) message = "Couldn't get your location. Search by stop name or code instead."
                else nearby = Geo.nearest(list, here.latitude, here.longitude)
            }
        }
    }

    Section("Bus stops") {
        place.stops.forEach { stop ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stop.name, style = MaterialTheme.typography.titleMedium)
                    Hint("Stop ${stop.code} · ${stop.road}")
                }
                IconButton(onClick = { onChange { p -> p.copy(stops = p.stops.filter { it.code != stop.code }) } }) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove ${stop.name}")
                }
            }
            val services = s.arrivals[stop.code].orEmpty().map { it.no }.union(stop.hidden).toList()
            if (services.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                Hint("Tap a bus number to show or hide it")
            }
            RowDivider()
        }

        Button(
            shape = FieldShape,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            onClick = {
            message = null
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                scope.launch {
                    val list = stops() ?: return@launch
                    val here = currentLocation(context)
                    if (here == null) message = "Couldn't get your location. Search by stop name or code instead."
                    else nearby = Geo.nearest(list, here.latitude, here.longitude)
                }
            } else {
                permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }) { Text("Find stops near me") }

        OutlinedTextField(colors = fieldColors(), shape = FieldShape,
            value = query,
            onValueChange = { query = it; nearby = emptyList() },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Or search a stop name or 5-digit code") },
        )
        LaunchedEffect(query) {
            if (query.isNotBlank()) {
                delay(300)
                stops()
            }
        }
        if (loading) Hint("Getting the bus stop list from LTA…")
        message?.let { Hint(it) }

        val results: List<Pair<Stop, Int?>> =
            if (query.isNotBlank()) Geo.search(allStops.orEmpty(), query).map { it to null }
            else nearby.map { it.first to it.second }
        results.forEach { (stop, metres) ->
            val added = place.stops.any { it.code == stop.code }
            Row(
                Modifier.fillMaxWidth().clickable(enabled = !added) {
                    onChange { p -> p.copy(stops = p.stops + stop) }
                    query = ""
                    nearby = emptyList()
                }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stop.name)
                    Hint(listOfNotNull(stop.code, stop.road, metres?.let { "$it m" }).joinToString(" · "))
                }
                Text(if (added) "Added" else "Add", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinesSection(place: Place, onChange: ((Place) -> Place) -> Unit) {
    Section("MRT line alerts") {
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
        Hint("Pick the lines you take from here. A disruption on one of them shows on the widget in orange.")
        Note("LTA doesn't publish live train arrival times, so this version shows line alerts only. Bus times are live.")
    }
}

@Composable
private fun LivePreview(s: AppState, place: Place) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            now = System.currentTimeMillis()
        }
    }
    Section("Next buses") {
        if (place.stops.isEmpty()) Hint("Add a bus stop above.")
        place.stops.forEach { stop ->
            Text(stop.name, style = MaterialTheme.typography.titleMedium)
            val services = s.arrivals[stop.code].orEmpty().filter { it.no !in stop.hidden }
            if (services.isEmpty()) Hint(if (s.transitUpdatedAt == 0L) "Not loaded yet" else "No buses right now")
            services.forEach { bus ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    // The same light green bus as on the widget.
                    Icon(
                        painterResource(R.drawable.ic_bus),
                        contentDescription = null,
                        tint = Color(if (LocalDark.current) 0xFF81C784 else 0xFF4CAF50),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(bus.no, fontWeight = FontWeight.Bold, modifier = Modifier.width(48.dp))
                    Text(bus.arrivals.filter { it > now - 60_000 }.take(3).joinToString(" · ") { Format.minutesUntil(it, now) }.ifEmpty { "–" })
                }
            }
        }
        val hit = Lta.affects(s.lineStatus, place.lines)
        if (hit.isNotEmpty()) {
            Text("Disrupted: " + hit.joinToString(", ") { Lta.LINES[it] ?: it }, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            s.lineStatus?.message?.takeIf { it.isNotBlank() }?.let { Hint(it) }
        } else if (place.lines.isNotEmpty() && s.lineStatus != null) {
            Hint("No line alerts")
        }
        when {
            s.transitError != null -> Text(s.transitError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            s.transitUpdatedAt > 0 -> Hint("Updated " + Format.clock(s.transitUpdatedAt))
        }
    }
}

@SuppressLint("MissingPermission")
private suspend fun currentLocation(context: Context): Location? {
    val lm = context.getSystemService(LocationManager::class.java) ?: return null
    val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER)
        .firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    val last = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
    if (provider == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return last
    return suspendCancellableCoroutine { cont ->
        runCatching {
            lm.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(context)) { loc -> cont.resume(loc ?: last) }
        }.onFailure { cont.resume(last) }
    } ?: last
}
