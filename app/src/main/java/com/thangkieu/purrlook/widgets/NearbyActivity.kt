package com.thangkieu.purrlook.widgets

import com.thangkieu.purrlook.ui.ScrollSheet
import com.thangkieu.purrlook.ui.sheetScroll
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
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.BusService
import com.thangkieu.purrlook.core.Favs
import com.thangkieu.purrlook.core.Format
import com.thangkieu.purrlook.core.Geo
import com.thangkieu.purrlook.core.Stop
import com.thangkieu.purrlook.data.Here
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.data.Transit
import com.thangkieu.purrlook.ui.BusLine
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import com.thangkieu.purrlook.ui.animatePlacement
import com.thangkieu.purrlook.ui.RoundAction
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.thangkieu.purrlook.ui.PurrlookTheme
import com.thangkieu.purrlook.work.Kind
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
    /** Stops you opened or folded by hand, by stop code; the rest follow the default (two nearest open). */
    private val opened = mutableStateMapOf<String, Boolean>()
    /** The bus row you tapped, as stop code|bus number. */
    private var marked by mutableStateOf<String?>(null)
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
            Refresh.now(applicationContext, Kind.Buses)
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
        // The sheet takes the page's tint, so each stop stands out as a white box, as on the Transport tab.
        ScrollSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = MaterialTheme.colorScheme.background) {
            // About three quarters of the screen at most, so the home screen still shows above it.
            val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.75f).dp
            Column(
                Modifier.fillMaxWidth().heightIn(max = maxHeight).sheetScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Buses near me", style = MaterialTheme.typography.headlineSmall)
                        Text(subtitle(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    RoundAction("Find buses near me again", painterResource(R.drawable.ic_refresh), enabled = phase != Phase.Locating && !fetching) { start() }
                }
                // The bar keeps its room when it's hidden, so the list doesn't jump each time buses reload.
                Box(Modifier.fillMaxWidth().height(4.dp)) {
                    if (phase == Phase.Locating || fetching) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                // Stops already on show stay while ↻ looks again, so the list doesn't go blank and come back.
                val showList = stops.isNotEmpty() && (phase == Phase.Ready || phase == Phase.Locating)
                if (showList) {
                    stops.forEachIndexed { i, (stop, metres) ->
                        // The two nearest stops start open; the rest start folded, showing only your favourites.
                        val open = opened[stop.code] ?: (i < 2)
                        StopCard(
                            open = open,
                            onToggle = { opened[stop.code] = !open },
                            stop = stop,
                            metres = metres,
                            buses = buses[stop.code],
                            failed = failed[stop.code] == true,
                            now = now,
                            placeName = place?.name,
                            saved = place?.stops?.any { it.code == stop.code } == true,
                            onAdd = { if (place != null) addStop(place.id, stop) },
                            favs = state.favBuses,
                        )
                    }
                }
                when (phase) {
                    Phase.Ready -> Unit
                    Phase.NoPermission -> Message("Location is off for Purr Widgets, so I can't tell which stops are near you.") {
                        FilledTonalButton(onClick = { ask.launch(Here.permissions) }) { Text("Allow location") }
                    }
                    Phase.NoLocation -> Message("Couldn't get your location. Is location on?") {}
                    Phase.NoKey -> Message("Add your LTA key in Purr Widgets' Transport tab first.") {}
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
        open: Boolean,
        onToggle: () -> Unit,
        stop: Stop,
        metres: Int,
        buses: List<BusService>?,
        failed: Boolean,
        now: Long,
        placeName: String?,
        saved: Boolean,
        onAdd: () -> Unit,
        favs: List<String>,
    ) {
        val c = MaterialTheme.colorScheme
        Surface(shape = MaterialTheme.shapes.large, color = c.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
            // The box eases open and shut, and the arrow turns, as drafted.
            val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, tween(260), label = "fold")
            Column(Modifier.animateContentSize(tween(260)).padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                        .clickable(onClickLabel = if (open) "Fold ${stop.name}" else "Open ${stop.name}", onClick = onToggle)
                        .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stop.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOfNotNull(stop.code, "$metres m").joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    if (placeName != null) {
                        IconButton(onClick = onAdd, enabled = !saved) {
                            Icon(
                                if (saved) Icons.Filled.Check else Icons.Filled.Add,
                                contentDescription = if (saved) "In $placeName" else "Add ${stop.name} to $placeName",
                                tint = if (saved) c.onSurfaceVariant else c.onSurface,
                            )
                        }
                    }
                    Box(Modifier.size(32.dp).clip(CircleShape).background(c.surfaceContainerLow), contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(R.drawable.ic_chevron_down),
                            contentDescription = null,
                            tint = c.onSurface,
                            modifier = Modifier.size(20.dp).rotate(turn),
                        )
                    }
                }
                val all = Favs.order(buses.orEmpty().filter { b -> b.arrivals.any { it > now - 60_000 } }, favs)
                val shown = if (open) all else all.filter { it.no in favs }
                val hidden = all.size - shown.size
                when {
                    buses == null && failed -> Hint("Couldn't load buses for this stop")
                    buses == null -> Hint("Loading…")
                    all.isEmpty() -> Hint("No buses right now")
                    else -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        shown.forEach { bus ->
                            androidx.compose.runtime.key(bus.no) {
                            val key = Favs.rowKey(stop.code, bus.no)
                            BusLine(
                                modifier = Modifier.animatePlacement(),
                                bus = bus,
                                now = now,
                                fav = bus.no in favs,
                                onFav = { toggleFav(bus.no) },
                                marked = marked == key,
                                onTap = { marked = if (marked == key) null else key },
                                timeWidth = 60.dp,
                                numberStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                                timeStyle = MaterialTheme.typography.bodyLarge,
                                laterColor = c.onSurfaceVariant,
                            )
                            }
                        }
                        if (!open && hidden > 0) {
                            val more = if (hidden == 1) "1 bus" else "$hidden buses"
                            Text(
                                if (shown.isEmpty()) "No favourites here · $more, tap to show" else "+ $more more · tap to show",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = c.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onToggle).padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Hint(text: String) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, end = 8.dp))
    }

    private fun toggleFav(no: String) {
        lifecycleScope.launch {
            Store.update(this@NearbyActivity) { st -> st.copy(favBuses = Favs.toggle(st.favBuses, no)) }
            // The bus widget shows favourites first too.
            runCatching { TransitWidget().updateAll(this@NearbyActivity) }
        }
    }

    companion object {
        const val EXTRA_PLACE = "place"
    }
}
