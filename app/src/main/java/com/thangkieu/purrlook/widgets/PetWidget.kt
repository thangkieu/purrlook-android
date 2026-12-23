package com.thangkieu.purrlook.widgets

import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.CoroutineWorker
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Care
import com.thangkieu.purrlook.core.Mood
import com.thangkieu.purrlook.core.Pet
import com.thangkieu.purrlook.core.PetConfig
import com.thangkieu.purrlook.core.Stage
import com.thangkieu.purrlook.data.Store
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Your cat or dog on the home screen. Feed, Play and Clean on the widget itself; the needs drop with
 * time, worked out whenever it redraws. 2×2 shows the pet and the button for its lowest need; from 3×3,
 * its name, three bars and all three buttons.
 */
class PetWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        PetClock.touch()
        val widgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(-1)
        val first = Store.get(context)
        provideContent {
            val state by Store.data(context).collectAsState(initial = first)
            val now by PetClock.now.collectAsState()
            CompositionLocalProvider(LocalPalette provides Palette(state.lookFor(widgetId), state.backdropFor(widgetId))) {
                PetContent(state, widgetId, now)
            }
        }
    }
}

/**
 * The time the pet widgets draw for. While Glance still has a widget open it redraws only when something
 * it reads has changed, so without this the picture just after a tap could stay once its 3 seconds are up.
 */
internal object PetClock {
    val now = MutableStateFlow(System.currentTimeMillis())

    fun touch() {
        now.value = System.currentTimeMillis()
    }
}

class PetWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PetWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        PetTick.schedule(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        // Forgets which pet these widgets showed. The pet itself stays.
        forget(context, appWidgetIds)
    }
}

/** Redraws the pet widgets about every 30 minutes so the bars and picture catch up. It never wakes the phone. */
object PetTick {
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<PetTickWorker>(30, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("pets", ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

class PetTickWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        PetClock.touch()
        runCatching { PetWidget().updateAll(applicationContext) }
        return Result.success()
    }
}

/** A tap on Feed, Play or Clean. The pet bites, runs or shakes once, within about 3 seconds, then shows its usual picture. */
class CareCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val what = parameters[CARE]?.let { name -> Care.entries.firstOrNull { it.name == name } } ?: return
        val id = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        PetClock.touch()
        val now = PetClock.now.value
        val zone = ZoneId.systemDefault()
        val state = Store.update(context) { st ->
            val species = st.widgetPet[id] ?: return@update st
            st.withPet(species) { it.care(what, now, zone) }
        }
        // Every widget showing this pet shows the same state.
        PetWidget().updateAll(context)
        if (state.widgetPet[id] == null) return
        delay(PetConfig.JUST_TAPPED_MS + 200)
        PetClock.touch()
        PetWidget().updateAll(context)
    }

    companion object {
        val CARE = ActionParameters.Key<String>("care")
    }
}

/** "Baby cat · 2 care days to grow", "Adult dog", or when it's asleep. */
internal fun petLine(pet: Pet, now: Long, zone: ZoneId): String {
    if (Pet.asleep(now, zone)) return "Asleep till ${PetConfig.SLEEP_UNTIL}:00"
    val kind = "${pet.stage.label} ${pet.species.label.lowercase()}"
    val left = pet.toNextStage ?: return kind
    return "$kind · $left care ${if (left == 1) "day" else "days"} to grow"
}

private val moodWords = mapOf(
    Mood.Neutral to "fine", Mood.Happy to "happy", Mood.Hungry to "hungry", Mood.Sad to "sad",
    Mood.Sleeping to "asleep", Mood.Eating to "eating", Mood.Playing to "playing", Mood.Dirty to "dirty",
)

@Composable
private fun PetContent(state: AppState, widgetId: Int, now: Long) {
    val size = LocalSize.current
    val pet = state.petFor(widgetId)
    val small = size.width < 220.dp || size.height < 220.dp
    Column(
        modifier = GlanceModifier.fillMaxSize().background(Look.petGround).cornerRadius(24.dp).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (pet == null) {
            Text(
                "Hold the widget and choose its settings to pick a cat or a dog",
                style = TextStyle(color = Look.muted, fontSize = 12.sp),
                maxLines = 4,
            )
            return@Column
        }
        val zone = ZoneId.systemDefault()
        val p = pet.at(now)
        val mood = pet.mood(now, zone)
        if (small) Small(p, mood, now, size.width, size.height) else Large(p, mood, now, zone, size.width, size.height)
    }
}

/**
 * Prototype: the short move just after a tap, made only by moving the pictures there are. Feed bites,
 * Play runs after a ball, Clean shakes off water. The launcher plays it once and it ends on a still pet.
 */
private fun moveViews(context: Context, pet: Pet, what: Care, mood: Mood, box: Dp): RemoteViews {
    val layout = when (what) {
        Care.Feed -> R.layout.widget_pet_bite
        Care.Play -> R.layout.widget_pet_run
        Care.Clean -> R.layout.widget_pet_shake
    }
    val views = RemoteViews(context.packageName, layout)
    views.setContentDescription(R.id.pet_move, "${pet.name}, ${moodWords[mood]}")
    views.setImageViewResource(R.id.pet_main, PetArt.of(pet.species, pet.stage, mood))
    if (what == Care.Play) {
        val running = PetArt.of(pet.species, pet.stage, Mood.Happy)
        views.setImageViewResource(R.id.pet_out, running)
        views.setImageViewResource(R.id.pet_back, running)
    }
    // A baby is smaller than its box; the space goes on top so its feet stay on the ground.
    val top = box.value * (1 - PetArt.scale(pet.stage)) * context.resources.displayMetrics.density
    views.setViewPadding(R.id.pet_move, 0, top.toInt(), 0, 0)
    return views
}

@Composable
private fun Sprite(pet: Pet, mood: Mood, now: Long, box: Dp) {
    val move = pet.justTapped(now)
    if (move != null) {
        // The full width, so the pet has room to run.
        AndroidRemoteViews(moveViews(LocalContext.current, pet, move, mood, box), modifier = GlanceModifier.fillMaxWidth().height(box))
        return
    }
    val side = box * PetArt.scale(pet.stage)
    // Bottom centre of its box, whatever the size of the picture file.
    Box(modifier = GlanceModifier.size(box), contentAlignment = Alignment.BottomCenter) {
        Image(
            provider = ImageProvider(PetArt.of(pet.species, pet.stage, mood)),
            contentDescription = "${pet.name}, ${moodWords[mood]}",
            contentScale = ContentScale.Fit,
            modifier = GlanceModifier.size(side),
        )
    }
}

/**
 * 2×2: only the pet, as big as fits. A tap on it does what it needs most (feed, play or clean),
 * the same as the one button the small widget used to have.
 */
@Composable
private fun Small(pet: Pet, mood: Mood, now: Long, width: Dp, height: Dp) {
    val what = pet.mostNeeded(now)
    val label = "${what.label} ${pet.name}"
    val box = (minOf(width, height) - 12.dp * 2).coerceIn(40.dp, 200.dp)
    Box(
        modifier = GlanceModifier.fillMaxSize()
            .clickable(actionRunCallback<CareCallback>(actionParametersOf(CareCallback.CARE to what.name)))
            .semantics { contentDescription = label },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Sprite(pet, mood, now, box)
    }
}

@Composable
private fun Large(pet: Pet, mood: Mood, now: Long, zone: ZoneId, width: Dp, height: Dp) {
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Text(pet.name, style = TextStyle(color = Look.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text(petLine(pet, now, zone), style = TextStyle(color = Look.muted, fontSize = 11.sp), maxLines = 1)
    }
    // What's left after the name, bars and buttons goes to the picture.
    val box = (height - 12.dp * 2 - 36.dp - 54.dp - 52.dp - 8.dp).coerceIn(48.dp, 220.dp)
    Sprite(pet, mood, now, box)
    val track = (width - 12.dp * 2 - 46.dp).coerceAtLeast(20.dp)
    Column(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Need("Food", pet.food, Color(0xFFD99400), track)
        Need("Fun", pet.fun_, Color(0xFF3E7CC4), track)
        Need("Clean", pet.clean, Color(0xFF2E8B7A), track)
    }
    val urgent = pet.mostNeeded(now)
    val anyLow = pet.food < PetConfig.HUNGRY_BELOW || pet.fun_ < PetConfig.SAD_BELOW || pet.clean < PetConfig.DIRTY_BELOW
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Care.entries.forEachIndexed { i, c ->
            if (i > 0) Spacer(GlanceModifier.width(6.dp))
            CareButton(pet, c, urgent = anyLow && c == urgent, modifier = GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun Need(label: String, value: Double, color: Color, track: Dp) {
    val palette = LocalPalette.current
    val low = value < 30
    val fill = if (low) palette.pair(Color(0xFFB42318), Color(0xFFFF9A8F)) else palette.pair(color, color)
    val spoken = "$label ${value.toInt()} out of 100"
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(16.dp).semantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = TextStyle(color = Look.muted, fontSize = 11.sp), maxLines = 1, modifier = GlanceModifier.width(42.dp))
        Box(modifier = GlanceModifier.width(track).height(6.dp).cornerRadius(3.dp).background(Look.tag), contentAlignment = Alignment.CenterStart) {
            val w = track * (value / 100.0).toFloat().coerceIn(0f, 1f)
            if (w > 0.5.dp) Box(modifier = GlanceModifier.width(w).height(6.dp).cornerRadius(3.dp).background(fill)) {}
        }
    }
}

/** A 48dp tap target with the button drawn inside it. The most urgent one is filled. */
@Composable
private fun CareButton(pet: Pet, what: Care, urgent: Boolean, modifier: GlanceModifier) {
    val palette = LocalPalette.current
    val label = "${what.label} ${pet.name}"
    Box(
        modifier = modifier.height(48.dp)
            .clickable(actionRunCallback<CareCallback>(actionParametersOf(CareCallback.CARE to what.name)))
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = GlanceModifier.fillMaxWidth().height(40.dp).cornerRadius(20.dp)
                .background(if (urgent) Look.accent else Look.chip),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                what.label,
                style = TextStyle(
                    color = if (urgent) palette.pair(Color.White, Color(0xFF0B2E2B)) else Look.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
    }
}
