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
import androidx.glance.action.Action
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
import com.thangkieu.purrlook.core.Gift
import com.thangkieu.purrlook.core.Gifts
import com.thangkieu.purrlook.core.Mood
import com.thangkieu.purrlook.core.Pet
import com.thangkieu.purrlook.core.PetConfig
import com.thangkieu.purrlook.core.PetMove
import com.thangkieu.purrlook.core.Species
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

/** Changes the pet on a widget after a tap. It moves for about 3 seconds, then shows its usual picture. */
private suspend fun tapped(context: Context, glanceId: GlanceId, change: (AppState, Species, Long, ZoneId) -> AppState) {
    val id = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
    PetClock.touch()
    val now = PetClock.now.value
    val zone = ZoneId.systemDefault()
    val state = Store.update(context) { st -> st.widgetPet[id]?.let { change(st, it, now, zone) } ?: st }
    // Every widget showing this pet shows the same state.
    PetWidget().updateAll(context)
    if (state.widgetPet[id] == null) return
    delay(PetConfig.JUST_TAPPED_MS + 200)
    PetClock.touch()
    PetWidget().updateAll(context)
}

/** A tap on the pet itself. */
class StrokeCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        tapped(context, glanceId) { st, species, now, zone -> st.withPet(species) { it.stroke(now, zone) } }
}

/** A tap on the gift beside the pet puts it in the album. */
class GiftCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        tapped(context, glanceId) { st, species, now, zone -> Gifts.pickUp(st, species, now, zone) }
}

/** A tap on Feed, Play or Clean. */
class CareCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val what = parameters[CARE]?.let { name -> Care.entries.firstOrNull { it.name == name } } ?: return
        tapped(context, glanceId) { st, species, now, zone -> st.withPet(species) { it.care(what, now, zone) } }
    }

    companion object {
        val CARE = ActionParameters.Key<String>("care")
    }
}

/** "Baby cat · 2 care days to grow", "Adult dog", when it's asleep, or what you just picked up. */
internal fun petLine(pet: Pet, now: Long, zone: ZoneId): String {
    pet.justFound(now)?.let { return "You found: ${it.label}" }
    if (Pet.asleep(now, zone)) return "Asleep till ${PetConfig.SLEEP_UNTIL}:00"
    if (pet.napping(now, zone)) return "Napping till ${PetConfig.NAP_UNTIL}:00"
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
        modifier = GlanceModifier.fillMaxSize().background(Look.petGround).cornerRadius(24.dp)
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = if (small || pet == null) 12.dp else 0.dp),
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
        // Out of the way while the pet moves.
        val gift = if (pet.justMoved(now) == null) Gifts.waiting(state, pet.species, now, zone) else null
        if (small) Small(p, mood, gift, now, zone, size.width, size.height) else Large(p, mood, gift, now, zone, size.width, size.height)
    }
}

/** The drawn move just after a tap. The launcher plays it once and it ends on a still pet. */
private fun moveViews(context: Context, pet: Pet, move: PetMove, frames: List<Int>, mood: Mood, box: Dp): RemoteViews {
    val views = RemoteViews(context.packageName, PetMoves.layout(move))
    views.setContentDescription(R.id.pet_move, "${pet.name}, ${moodWords[mood]}")
    views.setImageViewResource(R.id.pet_first, frames.first())
    frames.forEachIndexed { i, frame -> views.setImageViewResource(PetMoves.FRAME_VIEWS[i], frame) }
    views.setImageViewResource(R.id.pet_main, if (PetMoves.endsOnMood(move)) PetArt.of(pet.species, pet.stage, mood) else frames.last())
    // A baby is smaller than its box; the space goes on top so its feet stay on the ground.
    val top = box.value * (1 - PetArt.scale(pet.species, pet.stage)) * context.resources.displayMetrics.density
    views.setViewPadding(R.id.pet_move, 0, top.toInt(), 0, 0)
    return views
}

@Composable
private fun Sprite(pet: Pet, mood: Mood, now: Long, box: Dp) {
    val move = pet.justMoved(now)
    val frames = move?.let { PetMoves.frames(pet.species, pet.stage, it) }
    if (move != null && frames != null) {
        // The full width, so the pet has room to run.
        AndroidRemoteViews(moveViews(LocalContext.current, pet, move, frames, mood, box), modifier = GlanceModifier.fillMaxWidth().height(box))
        return
    }
    val side = box * PetArt.scale(pet.species, pet.stage)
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

/** The pet with whatever it left at its side. The gift is a tap target of its own. */
@Composable
private fun PetAndGift(pet: Pet, mood: Mood, gift: Gift?, now: Long, box: Dp, label: String, tap: Action, modifier: GlanceModifier) {
    Box(modifier = modifier, contentAlignment = Alignment.BottomEnd) {
        Box(
            modifier = GlanceModifier.fillMaxSize().clickable(tap).semantics { contentDescription = label },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Sprite(pet, mood, now, box)
        }
        if (gift != null) {
            Box(
                modifier = GlanceModifier.size(48.dp).clickable(actionRunCallback<GiftCallback>())
                    .semantics { contentDescription = "Pick up the ${gift.label}" },
                contentAlignment = Alignment.BottomCenter,
            ) {
                Image(provider = ImageProvider(PetArt.of(gift)), contentDescription = null, modifier = GlanceModifier.size(40.dp))
            }
        }
    }
}

private fun careAction(what: Care) = actionRunCallback<CareCallback>(actionParametersOf(CareCallback.CARE to what.name))

/** 2×2: only the pet, as big as fits. A tap on it does what it needs most, or strokes it when it needs nothing. */
@Composable
private fun Small(pet: Pet, mood: Mood, gift: Gift?, now: Long, zone: ZoneId, width: Dp, height: Dp) {
    val what = pet.smallTap(now, zone)
    val label = "${what?.label ?: "Stroke"} ${pet.name}"
    val box = (minOf(width, height) - 12.dp * 2).coerceIn(40.dp, 200.dp)
    val tap = if (what != null) careAction(what) else actionRunCallback<StrokeCallback>()
    PetAndGift(pet, mood, gift, now, box, label, tap, GlanceModifier.fillMaxSize())
}

@Composable
private fun Large(pet: Pet, mood: Mood, gift: Gift?, now: Long, zone: ZoneId, width: Dp, height: Dp) {
    // The name opens the album of what the pet has given you. It reaches up to the widget's edge, for a 48dp
    // target, and is as tall as the phone's text needs.
    Column(
        modifier = GlanceModifier.fillMaxWidth()
            .clickable(actionStartActivity(PetAlbumActivity.open(LocalContext.current))).padding(top = 12.dp, bottom = 2.dp),
    ) {
        Text(pet.name, style = TextStyle(color = Look.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text(petLine(pet, now, zone), style = TextStyle(color = Look.muted, fontSize = 11.sp), maxLines = 1)
    }
    // What's left after the name, bars and buttons goes to the picture.
    val text = textScale()
    val box = (height - 12.dp * 2 - 2.dp - 36.dp * text - 54.dp * text - 52.dp - 8.dp).coerceIn(48.dp, 220.dp)
    PetAndGift(
        pet, mood, gift, now, box, "Stroke ${pet.name}", actionRunCallback<StrokeCallback>(),
        GlanceModifier.fillMaxWidth().height(box),
    )
    val track = (width - 12.dp * 2 - 4.dp - 42.dp * text).coerceAtLeast(20.dp)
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

/** How much larger than normal the phone's text is set, so the rows around it can grow with it. */
@Composable
private fun textScale(): Float = LocalContext.current.resources.configuration.fontScale.coerceAtLeast(1f)

@Composable
private fun Need(label: String, value: Double, color: Color, track: Dp) {
    val palette = LocalPalette.current
    val low = value < 30
    val fill = if (low) palette.pair(Color(0xFFB42318), Color(0xFFFF9A8F)) else palette.pair(color, color)
    val spoken = "$label ${value.toInt()} out of 100"
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(16.dp * textScale()).semantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = TextStyle(color = Look.muted, fontSize = 11.sp), maxLines = 1, modifier = GlanceModifier.width(42.dp * textScale()))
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
            .clickable(careAction(what))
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
