package com.thangkieu.purrlook.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.ui.PurrlookTheme
import kotlinx.coroutines.launch

/** Asks which place (trains and buses) or album (photos) a new widget should show. */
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
        val isPhoto = provider.endsWith("PhotoWidgetProvider")
        val mode = runCatching { kotlinx.coroutines.runBlocking { Store.get(this@WidgetConfigActivity).themeMode } }
            .getOrDefault(com.thangkieu.purrlook.core.ThemeMode.System)
        setContent {
            PurrlookTheme(mode.isDark(androidx.compose.foundation.isSystemInDarkTheme())) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Chooser(isPhoto) { id -> choose(isPhoto, id) }
                }
            }
        }
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private fun choose(isPhoto: Boolean, id: String?) {
        lifecycleScope.launch {
            Store.update(this@WidgetConfigActivity) { st ->
                when {
                    id == null -> st
                    isPhoto -> st.copy(widgetAlbum = st.widgetAlbum + (widgetId to id))
                    else -> st.copy(widgetPlace = st.widgetPlace + (widgetId to id))
                }
            }
            if (isPhoto) {
                PhotoWidgetProvider.updateAll(this@WidgetConfigActivity)
            } else {
                runCatching {
                    val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(widgetId)
                    TransitWidget().update(this@WidgetConfigActivity, glanceId)
                }
            }
            setResult(Activity.RESULT_OK, resultIntent())
            finish()
        }
    }
}

@Composable
private fun Chooser(isPhoto: Boolean, onChoose: (String?) -> Unit) {
    var state by remember { mutableStateOf<AppState?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { state = Store.get(context) }
    val s = state ?: return
    val options: List<Pair<String, String>> =
        if (isPhoto) s.albums.map { it.id to "${it.name} · ${count(it.photos.size, "photo")}" }
        else s.places.map { it.id to "${it.name} · ${count(it.stops.size, "stop")}" } +
            (AppState.NEAR_ME to "Near me · the closest stops each time you tap ↻")
    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
        Text(
            if (isPhoto) "Which album should this widget show?" else "Which place should this widget show?",
            style = MaterialTheme.typography.titleLarge,
        )
        if (!isPhoto && s.places.isEmpty()) {
            Text("You haven't added a place yet. Add one in Purrlook under Trains and buses.", modifier = Modifier.padding(top = 16.dp))
        }
        if (options.isEmpty()) {
            Text(
                "You can add albums in Purrlook later.",
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                "Add the widget",
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 24.dp).clickable { onChoose(null) },
            )
            return@Column
        }
        Column(modifier = Modifier.padding(top = 16.dp)) {
            options.forEach { (id, label) ->
                Text(
                    label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().clickable { onChoose(id) }.padding(vertical = 16.dp),
                )
                HorizontalDivider()
            }
        }
    }
}

private fun count(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
