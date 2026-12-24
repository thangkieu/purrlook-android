package com.thangkieu.purrlook.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backdrop
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.core.WidgetStyle
import com.thangkieu.purrlook.core.withBackdrop
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.data.WeatherData
import com.thangkieu.purrlook.ui.PurrlookTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Setup for the weather widget: Near me, one of your saved places, or one of NEA's 47 town areas,
 * plus the widget's look. Opens when you add the widget, and again from its settings.
 */
class WeatherSetupActivity : ComponentActivity() {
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
        val state = runCatching { runBlocking { Store.get(this@WeatherSetupActivity) } }.getOrDefault(AppState())
        setContent {
            PurrlookTheme(state.themeMode.isDark(isSystemInDarkTheme())) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    WeatherSetup(widgetId, state) { pick, style -> save(pick, style) }
                }
            }
        }
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private fun save(pick: String, style: WidgetStyle) {
        val context = this
        lifecycleScope.launch {
            Store.update(context) { it.copy(widgetArea = it.widgetArea + (widgetId to pick), widgetStyle = it.widgetStyle + (widgetId to style)) }
            runCatching { WeatherWidget().update(context, GlanceAppWidgetManager(context).getGlanceIdBy(widgetId)) }
            setResult(Activity.RESULT_OK, resultIntent())
            finish()
        }
    }
}

private data class AreaChoice(val id: String, val title: String, val caption: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeatherSetup(widgetId: Int, first: AppState, onSave: (String, WidgetStyle) -> Unit) {
    val context = LocalContext.current
    val state by Store.data(context).collectAsState(initial = first)
    var pick by remember { mutableStateOf(first.widgetArea[widgetId] ?: AppState.NEAR_ME) }
    var query by remember { mutableStateOf("") }
    var look by remember { mutableStateOf(first.lookFor(widgetId)) }
    var backdrop by remember { mutableStateOf(first.backdropFor(widgetId)) }
    val existing = widgetId in first.widgetArea
    // The area list comes from NEA's 2-hour forecast; fetch it once if Purr Widgets has none yet.
    LaunchedEffect(Unit) { if (first.weather.areas.isEmpty()) runCatching { WeatherData.refresh(context) } }

    val fixed = buildList {
        add(AreaChoice(AppState.NEAR_ME, "Near me", "The area you're in when you tap ↻"))
        state.places.filter { p -> p.stops.any { it.lat != 0.0 || it.lon != 0.0 } }.forEach {
            add(AreaChoice(AppState.PLACE + it.id, it.name, "Your saved place"))
        }
    }
    val areas = state.weather.areas.map { it.name }.sorted()
        .filter { query.isBlank() || it.contains(query.trim(), ignoreCase = true) }
        .map { AreaChoice(it, it, "NEA area") }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            item {
                Text("Weather", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
                Text(
                    "Rain for the next 2 hours, heat now and today's forecast, from NEA. Pick where it's for.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
            }
            items(fixed, key = { it.id }) { c -> ChoiceRow(c, c.id == pick) { pick = c.id } }
            item {
                Text(
                    "Or an area",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Search NEA's areas") },
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
                if (state.weather.areas.isEmpty()) {
                    Text(
                        state.weatherError ?: "Loading NEA's areas…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(areas, key = { "a:" + it.id }) { c -> ChoiceRow(c, c.id == pick) { pick = c.id } }
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 16.dp),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Segments("Look", listOf("Phone", "Light", "Dark"), look.ordinal) { look = ThemeMode.entries[it] }
                        Segments("Background", listOf("Solid", "Frosted", "See-through"), backdrop.ordinal) { backdrop = Backdrop.entries[it] }
                    }
                }
            }
        }
        Button(
            onClick = { onSave(pick, first.styleFor(widgetId).copy(look = look).withBackdrop(backdrop)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).height(56.dp),
        ) {
            Text(if (existing) "Save" else "Add widget", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ChoiceRow(c: AreaChoice, on: Boolean, onPick: () -> Unit) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onPick).padding(horizontal = 4.dp, vertical = 12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(c.title, style = MaterialTheme.typography.bodyLarge)
                Text(c.caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (on) Icon(Icons.Filled.Check, contentDescription = "Chosen", tint = MaterialTheme.colorScheme.primary)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Segments(label: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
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
