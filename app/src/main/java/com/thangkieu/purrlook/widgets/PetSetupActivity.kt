package com.thangkieu.purrlook.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backdrop
import com.thangkieu.purrlook.core.Festival
import com.thangkieu.purrlook.core.Mood
import com.thangkieu.purrlook.core.Pet
import com.thangkieu.purrlook.core.PetConfig
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.core.Stage
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.core.WidgetStyle
import com.thangkieu.purrlook.core.withBackdrop
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.ui.PurrlookTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Setup for the pet widget: which kind, and its name. One of each at most; picking one you already
 * have brings it back as it is, the name box renames it, and Start over makes it a baby again.
 */
class PetSetupActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var state by mutableStateOf(AppState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, resultIntent())
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        state = runCatching { runBlocking { Store.get(this@PetSetupActivity) } }.getOrDefault(AppState())
        setContent {
            PurrlookTheme(state.themeMode.isDark(isSystemInDarkTheme())) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    PetSetup(widgetId, state, ::change) { species, name, style -> save(species, name, style) }
                }
            }
        }
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    /** Changes a pet you already have, right away, without waiting for Save. */
    private fun change(species: Species, how: (Pet) -> Pet) {
        val context = this
        lifecycleScope.launch {
            state = Store.update(context) { st -> st.withPet(species, how) }
            runCatching { PetWidget().updateAll(context) }
        }
    }

    private fun save(species: Species, name: String, style: WidgetStyle) {
        val context = this
        val now = System.currentTimeMillis()
        lifecycleScope.launch {
            Store.update(context) { st ->
                val pet = st.pets[species]?.copy(name = name) ?: Pet(species, name, savedAt = now)
                st.copy(
                    pets = st.pets + (species to pet),
                    widgetPet = st.widgetPet + (widgetId to species),
                    widgetStyle = st.widgetStyle + (widgetId to style),
                )
            }
            runCatching { PetWidget().update(context, GlanceAppWidgetManager(context).getGlanceIdBy(widgetId)) }
            // A rename shows on every widget of this pet.
            runCatching { PetWidget().updateAll(context) }
            PetTick.schedule(context)
            setResult(Activity.RESULT_OK, resultIntent())
            finish()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PetSetup(widgetId: Int, state: AppState, onChange: (Species, (Pet) -> Pet) -> Unit, onSave: (Species, String, WidgetStyle) -> Unit) {
    var species by remember { mutableStateOf(state.widgetPet[widgetId] ?: Species.Cat) }
    var names by remember { mutableStateOf(Species.entries.associateWith { state.pets[it]?.name ?: "" }) }
    var look by remember { mutableStateOf(state.lookFor(widgetId)) }
    var backdrop by remember { mutableStateOf(state.backdropFor(widgetId)) }
    var festive by remember { mutableStateOf(state.styleFor(widgetId).festive) }
    var asking by remember { mutableStateOf(false) }
    var titleTaps by remember { mutableIntStateOf(0) }
    val existing = widgetId in state.widgetPet
    val have = state.pets[species]
    val name = names[species].orEmpty()

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Pet",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = 20.dp).pointerInput(Unit) { detectTapGestures { titleTaps++ } },
            )
            Text(
                "Pick a pet and give it a name. It lives in Purr Widgets, so removing the widget keeps it, and adding it again brings it back.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Species.entries.chunked(2).forEach { row ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { s ->
                        PetCard(s, state.pets[s], on = s == species, Modifier.weight(1f).fillMaxHeight().clickable { species = s })
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { v -> names = names + (species to v.take(20)) },
                singleLine = true,
                label = { Text("Name") },
                supportingText = { Text(if (have != null) "Your ${species.label.lowercase()} comes back as it was. A new name renames it." else "Up to 20 letters.") },
                modifier = Modifier.fillMaxWidth(),
            )
            if (have != null) TextButton(onClick = { asking = true }) { Text("Start over with ${have.name}") }
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Picker("Look", listOf("Phone", "Light", "Dark"), look.ordinal) { look = ThemeMode.entries[it] }
                    // On the pet widget, the solid background is the room it lives in.
                    Picker("Background", listOf("Room", "Frosted", "See-through"), backdrop.ordinal) { backdrop = Backdrop.entries[it] }
                    // Only the room can be decorated.
                    if (backdrop == Backdrop.Solid) FestiveSwitch(festive) { festive = it }
                }
            }
            if (titleTaps >= TESTER_TAPS && have != null) Tester(have) { onChange(species, it) }
        }
        Button(
            onClick = { onSave(species, name.trim().ifBlank { species.label }, state.styleFor(widgetId).copy(look = look, festive = festive).withBackdrop(backdrop)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).height(56.dp),
        ) {
            Text(if (existing) "Save" else "Add widget", style = MaterialTheme.typography.titleMedium)
        }
    }
    if (asking && have != null) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Start over with ${have.name}?") },
            text = {
                Text(
                    "${have.name} becomes a baby ${species.label.lowercase()} again. Its care days and any gifts still waiting are cleared, and this can't be undone. " +
                        "Its name and your gift album stay.",
                )
            },
            confirmButton = { TextButton(onClick = { asking = false; onChange(species) { it.startOver(System.currentTimeMillis()) } }) { Text("Start over") } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
        )
    }
}

/** A kind of pet to pick: yours as it is now, or a new baby. */
@Composable
private fun PetCard(species: Species, pet: Pet?, on: Boolean, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = if (on) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painterResource(PetArt.of(species, pet?.stage ?: Stage.Baby, Mood.Neutral)),
                contentDescription = null,
                modifier = Modifier.size(88.dp),
            )
            Text(pet?.name ?: species.label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                if (pet == null) "New" else "${pet.stage.label} ${species.label.lowercase()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun FestiveSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Festive room", style = MaterialTheme.typography.titleSmall)
            Text(
                "Decorated for Christmas, Chinese New Year, Hari Raya Puasa, National Day, Mid-Autumn and Deepavali, from a week before each.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = on, onCheckedChange = null)
    }
}

/** This many taps on the title show the tester's part, until the screen closes. */
private const val TESTER_TAPS = 7

/** For testing only: growing up without waiting for the days to pass, hide and seek without waiting for luck, and a holiday's room on any day. */
@Composable
private fun Tester(pet: Pet, onChange: ((Pet) -> Pet) -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Picker("Tester: age", Stage.entries.map { it.label }, pet.stage.ordinal) { i ->
                val days = when (Stage.entries[i]) {
                    Stage.Baby -> 0
                    Stage.Young -> PetConfig.YOUNG_AT
                    Stage.Adult -> PetConfig.ADULT_AT
                }
                onChange { it.copy(careDays = days) }
            }
            Text(
                "Care days: ${pet.careDays}. Young from ${PetConfig.YOUNG_AT}, adult from ${PetConfig.ADULT_AT}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { onChange { it.copy(careDays = it.careDays + 1) } }) { Text("Add a care day") }
            TextButton(onClick = { onChange { it.hide(System.currentTimeMillis()) } }) { Text("Start hide and seek") }
            val rooms = listOf(null) + Festival.entries
            TextButton(onClick = { onChange { it.copy(testRoom = rooms[(rooms.indexOf(it.testRoom) + 1) % rooms.size]) } }) {
                Text("Festive room: ${pet.testRoom?.holiday?.occasion ?: "by the date"}")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Picker(label: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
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
