package com.thangkieu.purrlook.widgets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.BusService
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.Geo
import com.thangkieu.purrlook.core.Stop
import com.thangkieu.purrlook.data.Here
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.data.Transit
import com.thangkieu.purrlook.ui.PurrlookTheme
import com.thangkieu.purrlook.work.Refresh
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Opens from the location button on a bus widget for a saved place: a sheet over the home screen with
 * buses at the stops near where you are now. Location is read once when it opens (and on ↻), while the
 * sheet is on screen, never in the background. Buses are fetched again every minute while it stays open,
 * and the minutes count down every second. A stop can be added to the widget's place from here.
 */
class NearbyActivity : ComponentActivity() {
    private enum class Phase { Asking, Locating, Ready, NoPermission, NoLocation, NoKey, NoStops }

    private var phase by mutableStateOf(Phase.Asking)
    private var stops by mutableStateOf<List<Pair<Stop, Int>>>(emptyList())
    private val buses = mutableStateMapOf<String, List<BusService>>()
    private val failed = mutableStateMapOf<String, Boolean>()
    private var fetching by mutableStateOf(false)
    private var updatedAt by mutableLongStateOf(0L)
    private var key = ""
    private var loadJob: Job? = null

    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) load() else phase = Phase.NoPermission
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        skipTransition(opening = true)
        skipTransition(opening = false)
        super.onCreate(savedInstanceState)
        seeThroughBars()
        val first = runCatching { runBlocking { Store.get(this@NearbyActivity) } }.getOrDefault(AppState())
        key = first.ltaKey
        val placeId = intent.getStringExtra(EXTRA_PLACE)
        setContent {
            val state by Store.data(this).collectAsState(initial = first)
            val dark = state.themeMode.isDark(isSystemInDarkTheme())
            PurrlookTheme(dark) {
                Sheet(state, placeId, onClose = { finish() })
            }
        }
        start()
        // Fresh buses every minute while the sheet is on screen; nothing runs once it's closed or hidden.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(60_000)
                    if (phase == Phase.Ready) fetch()
                }
            }
        }
    }

    private fun start() {
        when {
            key.isBlank() -> phase = Phase.NoKey
            Here.allowed(this) -> load()
            else -> ask.launch(Here.permissions)
        }
    }

    /** Reads where the phone is, picks the stops around it and fetches their buses. */
    private fun load() {
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            phase = Phase.Locating
            val here = runCatching { Here.now(this@NearbyActivity) }.getOrNull()
            if (here == null) {
                phase = Phase.NoLocation
                return@launch
            }
            val all = runCatching { Transit.busStops(this@NearbyActivity, key) }.getOrDefault(emptyList())
            if (all.isEmpty()) {
                phase = Phase.NoStops
                return@launch
            }
            stops = Geo.walk(all, here.latitude, here.longitude)
            buses.keys.retainAll(stops.map { it.first.code }.toSet())
            phase = Phase.Ready
            fetch()
        }
    }

    /** All the stops at once; each fills in as its answer comes. */
    private suspend fun fetch() {
        fetching = true
        coroutineScope {
            stops.map { (stop, _) ->
                async {
                    val got = runCatching { Transit.arrivalsAt(key, stop.code) }.getOrNull()
                    if (got != null) buses[stop.code] = got
                    failed[stop.code] = got == null
                }
            }.awaitAll()
        }
        updatedAt = System.currentTimeMillis()
        fetching = false
    }

    private fun addStop(placeId: String, stop: Stop) {
        lifecycleScope.launch {
            Store.update(this@NearbyActivity) { st ->
                st.copy(places = st.places.map { p ->
                    if (p.id == placeId && p.stops.none { it.code == stop.code }) p.copy(stops = p.stops + stop) else p
                })
            }
            Refresh.now(applicationContext)
        }
    }

    override fun finish() {
        super.finish()
        if (android.os.Build.VERSION.SDK_INT < 34) skipTransition(opening = false)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Sheet(state: AppState, placeId: String?, onClose: () -> Unit) {
        val place = state.places.firstOrNull { it.id == placeId }
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1_000)
            }
        }
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            // About three quarters of the screen at most, so the home screen still shows above it.
            val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.75f).dp
            Column(
                Modifier.fillMaxWidth().heightIn(max = maxHeight).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Buses near me", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(subtitle(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalIconButton(onClick = { start() }, enabled = phase != Phase.Locating && !fetching) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Find buses near me again")
                    }
                }
                // The bar keeps its room when it's hidden, so the list doesn't jump each time buses reload.
                Box(Modifier.fillMaxWidth().height(4.dp)) {
                    if (phase == Phase.Locating || fetching) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                // Stops already on show stay while ↻ looks again, so the list doesn't go blank and come back.
                val showList = stops.isNotEmpty() && (phase == Phase.Ready || phase == Phase.Locating)
                if (showList) {
                    stops.forEach { (stop, metres) ->
                        StopCard(
                            stop = stop,
                            metres = metres,
                            buses = buses[stop.code],
                            failed = failed[stop.code] == true,
                            now = now,
                            placeName = place?.name,
                            saved = place?.stops?.any { it.code == stop.code } == true,
                            onAdd = { if (place != null) addStop(place.id, stop) },
                        )
                    }
                }
                when (phase) {
                    Phase.Ready -> Unit
                    Phase.NoPermission -> Message("Location is off for Purrlook, so I can't tell which stops are near you.") {
                        FilledTonalButton(onClick = { ask.launch(Here.permissions) }) { Text("Allow location") }
                    }
                    Phase.NoLocation -> Message("Couldn't get your location. Is location on?") {}
                    Phase.NoKey -> Message("Add your LTA key in Purrlook's Transport tab first.") {}
                    Phase.NoStops -> Message("Couldn't load the bus stop list from LTA. Check your connection and tap ↻.") {}
                    Phase.Asking, Phase.Locating -> Unit
                }
            }
        }
    }

    private fun subtitle(): String = when (phase) {
        Phase.Locating, Phase.Asking -> if (stops.isEmpty()) "Finding stops near you…" else "Looking again…"
        Phase.Ready -> {
            val count = if (stops.size == 1) "1 stop" else "${stops.size} stops"
            val far = if (stops.all { it.second <= 500 }) " within 500 m" else ""
            count + far + if (updatedAt > 0) " · updated " + Format.clock(updatedAt) else ""
        }
        else -> " "
    }

    @Composable
    private fun Message(text: String, action: @Composable () -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            action()
        }
    }

    @Composable
    private fun StopCard(
        stop: Stop,
        metres: Int,
        buses: List<BusService>?,
        failed: Boolean,
        now: Long,
        placeName: String?,
        saved: Boolean,
        onAdd: () -> Unit,
    ) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stop.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(stop.code, stop.road.ifBlank { null }, "$metres m").joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (placeName != null) {
                        IconButton(onClick = onAdd, enabled = !saved) {
                            Icon(
                                if (saved) Icons.Filled.Check else Icons.Filled.Add,
                                contentDescription = if (saved) "In $placeName" else "Add ${stop.name} to $placeName",
                                tint = if (saved) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                val shown = buses.orEmpty().filter { b -> b.arrivals.any { it > now - 60_000 } }
                when {
                    buses == null && failed -> Hint("Couldn't load buses for this stop")
                    buses == null -> Hint("Loading…")
                    shown.isEmpty() -> Hint("No buses right now")
                    else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { shown.forEach { BusRow(it, now) } }
                }
            }
        }
    }

    @Composable
    private fun Hint(text: String) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp))
    }

    /**
     * One bus, laid out like the app's Next buses: up to three times, each in full ("1 min") in its own
     * column on the right. The next bus keeps full colour; the later ones are dimmer.
     */
    @Composable
    private fun BusRow(bus: BusService, now: Long) {
        val doubleDeck = bus.nextType(now) == "DD"
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp).padding(end = 8.dp)) {
            Icon(
                painterResource(if (doubleDeck) R.drawable.ic_bus_dd else R.drawable.ic_bus),
                contentDescription = if (doubleDeck) "Double decker" else null,
                // The widget's bus green, lighter on a dark sheet.
                tint = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF81C784) else Color(0xFF4CAF50),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(bus.no, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
            val times = bus.arrivals.filter { it > now - 60_000 }.take(3)
            repeat(3) { k ->
                val t = times.getOrNull(k)
                Text(
                    when {
                        t != null -> Format.minutesUntil(t, now)
                        k == 0 -> "–"
                        else -> ""
                    },
                    modifier = Modifier.width(68.dp),
                    textAlign = TextAlign.End,
                    fontWeight = if (k == 0) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (k == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    maxLines = 1,
                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
    }

    companion object {
        const val EXTRA_PLACE = "place"
    }
}
