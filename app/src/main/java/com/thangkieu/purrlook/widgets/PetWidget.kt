package com.thangkieu.purrlook.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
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
import androidx.glance.layout.fillMaxHeight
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
import androidx.glance.unit.ColorProvider
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.CoroutineWorker
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backdrop
import com.thangkieu.purrlook.core.Care
import com.thangkieu.purrlook.core.Chase
import com.thangkieu.purrlook.core.Festival
import com.thangkieu.purrlook.core.Gift
import com.thangkieu.purrlook.core.Gifts
import com.thangkieu.purrlook.core.Hiding
import com.thangkieu.purrlook.core.Mood
import com.thangkieu.purrlook.core.Pet
import com.thangkieu.purrlook.core.PetConfig
import com.thangkieu.purrlook.core.PetMove
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.data.Store
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Your pet on the home screen. Feed, Play and Clean on the widget itself; the needs drop with
 * time, worked out whenever it redraws. It lives in a small room; [petPlan] fits the room to the widget's size.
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
            val backdrop = state.backdropFor(widgetId)
            // The lights go out in the room while the pet sleeps at night, whatever the theme.
            val lightsOut = backdrop == Backdrop.Solid && state.petFor(widgetId) != null && Pet.asleep(now, ZoneId.systemDefault())
            val look = if (lightsOut) ThemeMode.Dark else state.lookFor(widgetId)
            CompositionLocalProvider(LocalPalette provides Palette(look, backdrop)) {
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

/** Redraws the pet widgets about every 30 minutes so the rings and picture catch up. It never wakes the phone. */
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

/** Changes the pet on a widget after a tap. It moves for about 3 seconds, then shows its usual picture. A question stays up a little longer. */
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
    if (state.petFor(id)?.asks(PetClock.now.value) == null) return
    delay(PetConfig.TALK_MS - PetConfig.JUST_TAPPED_MS)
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

/** A tap on one of the boxes in hide and seek. */
class SeekCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val place = parameters[PLACE] ?: return
        tapped(context, glanceId) { st, species, now, zone -> st.withPet(species) { it.seek(place, now, zone) } }
    }

    companion object {
        val PLACE = ActionParameters.Key<Int>("place")
    }
}

/** A tap on Feed, Play or Clean. */
class CareCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val what = parameters[CARE]?.let { name -> Care.entries.firstOrNull { it.name == name } } ?: return
        tapped(context, glanceId) { st, species, now, zone -> st.withPet(species) { it.care(what, now, zone, canHide = parameters[CAN_HIDE] == true) } }
    }

    companion object {
        val CARE = ActionParameters.Key<String>("care")
        /** Whether the widget has room for the boxes of hide and seek. */
        val CAN_HIDE = ActionParameters.Key<Boolean>("canHide")
    }
}

/** "Baby cat · 2 days to grow", "Adult dog", when it's asleep, or what you just picked up. [short] leaves out the days. */
internal fun petLine(pet: Pet, now: Long, zone: ZoneId, short: Boolean = false): String {
    pet.justFound(now)?.let { return "You found: ${it.label}" }
    if (Pet.asleep(now, zone)) return "Asleep till ${PetConfig.SLEEP_UNTIL}:00"
    if (pet.napping(now, zone)) return "Napping till ${PetConfig.NAP_UNTIL}:00"
    val kind = "${pet.stage.label} ${pet.species.label.lowercase()}"
    val left = pet.toNextStage
    if (left == null || short) return kind
    return "$kind · $left ${if (left == 1) "day" else "days"} to grow"
}

/** The line under the name during hide and seek. */
internal fun hidingLine(pet: Pet, game: Hiding): String = when {
    game.found -> "You found me!"
    game.looked.isEmpty() -> "Hiding! Tap a ${pet.species.hidesIn.word}"
    else -> "Not there. Try again"
}

private val moodWords = mapOf(
    Mood.Neutral to "fine", Mood.Happy to "happy", Mood.Hungry to "hungry", Mood.Sad to "sad",
    Mood.Sleeping to "asleep", Mood.Eating to "eating", Mood.Playing to "playing", Mood.Dirty to "dirty",
)

/** The colours of the room and what's in it, dressed up in [decor] at a holiday. The dark ones are also for the night. */
private class Room(p: Palette, val decor: Decor?) {
    val wall = if (p.solid) p.pair(decor?.paint ?: Color(0xFFDDD7F0), Color(0xFF37325A)) else p.background
    val floor = p.pair(Color(0xFFC6BBE4), Color(0xFF2A2546))
    val skirting = p.pair(Color(0xFFB1A4D6), Color(0xFF4D4677))
    val rug = p.pair(Color(0xFFF3DFE3), Color(0xFF5B4A78))
    val rugEdge = p.pair(Color(0xFFE3BFC8), Color(0xFF75608F))
    val shelf = p.pair(Color(0xFFA87B55), Color(0xFF7C5B4A))
    val ink = p.pair(Color(0xFF2A2140), Color(0xFFF3EFFF))
    val soft = p.pair(Color(0xFF554B70), Color(0xFFC5BCE4))
    /** White buttons would vanish on a plain white card. */
    val button = p.pair(if (p.solid) Color.White else Color(0xFFEBE6F7), Color(0xFF4B4474))
    val track = p.pair(if (p.solid) Color(0xFFDDD7EA) else Color(0xFFCFC7E4), Color(0xFF352F58))
    val grown = p.pair(Color(0xFF7C5CC4), Color(0xFFB79CF2))
    private val low = p.pair(Color(0xFFE0402B), Color(0xFFFF7A66))
    private val full = mapOf(
        Care.Feed to p.pair(Color(0xFFE09A0C), Color(0xFFE8A52A)),
        Care.Play to p.pair(Color(0xFF3E7CC4), Color(0xFF5B9BE4)),
        Care.Clean to p.pair(Color(0xFF2E9482), Color(0xFF45B8A3)),
    )

    fun ring(pet: Pet, what: Care): ColorProvider = if (pet.low(what)) low else full.getValue(what)
}

@Composable
private fun PetContent(state: AppState, widgetId: Int, now: Long) {
    val size = LocalSize.current
    val pet = state.petFor(widgetId)
    val zone = ZoneId.systemDefault()
    val solid = LocalPalette.current.solid
    val festival = if (solid && state.styleFor(widgetId).festive) pet?.testRoom ?: Festival.on(Instant.ofEpochMilli(now).atZone(zone).toLocalDate()) else null
    val room = Room(LocalPalette.current, festival?.decor)
    val card = GlanceModifier.fillMaxSize().background(room.wall).cornerRadius(24.dp)
    if (pet == null) {
        Column(modifier = card.padding(12.dp)) {
            Text(
                "Hold the widget and choose its settings to pick a pet",
                style = TextStyle(color = room.soft, fontSize = 12.sp),
                maxLines = 4,
            )
        }
        return
    }
    val p = pet.at(now)
    val mood = pet.mood(now, zone)
    val plan = petPlan(size.width.value, size.height.value, textScale())
    val places = plan.places(size.width.value)
    // A widget too narrow for the boxes shows the pet as usual.
    val game = if (places != null) pet.hidingAt(now, zone) else null
    // Out of the way while the pet moves or hides.
    val gift = if (pet.justMoved(now) == null && game == null) Gifts.waiting(state, pet.species, now, zone) else null
    val shelf = Gifts.latest(state, 3)
    val context = LocalContext.current
    val measure = remember(context) { BubbleArt.measure(context) }
    val face = p.face
    // One bubble at a time. The pet steps back from it, and comes forward again once it's gone.
    val question = if (game == null) pet.asks(now)?.let { plan.askBubble(it, size.width.value, textScale(), face, measure) } else null
    val found = game == null && pet.justFound(now) != null
    val hint = if (question == null && (gift != null || found)) plan.giftBubble(GIFT_WORDS, size.width.value, textScale(), face, measure) else null
    val bubble = question ?: if (found) plan.giftBubble(listOf("Saved!"), size.width.value, textScale(), face, measure)?.copy(tail = null) else hint
    val here = plan.copy(pet = (question ?: hint)?.pet ?: plan.pet)
    // Glance draws at most 10 children in a box, back to front.
    Box(modifier = card, contentAlignment = Alignment.TopStart) {
        val scene = p.species.home.scene
        if (solid) Furniture(plan, room, now, zone, rug = scene == null && game == null, corner = game == null && plan.cornerShows(scene))
        if (plan.shelf != null && (solid || shelf.isNotEmpty())) At(plan.shelf) { GiftShelf(shelf, room, solid) }
        if (game != null && places != null) {
            if (game.found) Sprite(p, mood, now, plan.popOut(places[game.place], size.width.value), size.width.value)
            else HidingPlaces(p, game, places)
        } else {
            if (scene != null) At(here.home(scene), low = true) { OwnHome(scene, room.decor) }
            Sprite(p, mood, now, if (scene != null) here.petIn(scene) else here.pet, size.width.value)
        }
        // Smaller than the picture, which is empty at the sides and above the head. The pet moving shows the
        // tap worked; the usual ripple would flash a box around it.
        val side = here.pet.w
        if (game == null) At(Spot(here.pet.x + side * 0.1f, here.pet.y + side * 0.2f, side * 0.8f, side * 0.8f), low = true) {
            Box(
                modifier = GlanceModifier.fillMaxSize().clickable(actionRunCallback<StrokeCallback>(), rippleOverride = R.drawable.no_ripple)
                    .semantics { contentDescription = "Stroke ${pet.name}" },
            ) {}
        }
        if (question?.hides != Hides.Name) At(plan.name) { NameAndLine(p, plan, room, now, zone, game, line = plan.line && question?.hides != Hides.Line) }
        val grown = p.grown
        if (plan.growth != null && grown != null) At(plan.growth) { GrowthBar(grown, plan.growth.w, room) }
        if (gift != null || bubble != null) Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
            if (gift != null) At(plan.gift, low = true) {
                Box(
                    modifier = GlanceModifier.fillMaxSize().clickable(actionRunCallback<GiftCallback>(), rippleOverride = R.drawable.no_ripple)
                        .semantics { contentDescription = "Pick up the ${gift.label}" },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Image(provider = ImageProvider(PetArt.of(gift)), contentDescription = null, modifier = GlanceModifier.size(40.dp))
                }
            }
            if (bubble != null) At(bubble.whole, low = true) {
                Image(
                    provider = ImageProvider(BubbleArt.draw(context, bubble)),
                    contentDescription = bubble.lines.joinToString(" "),
                    contentScale = ContentScale.FillBounds,
                    // The bubble over the gift is a larger target for the same tap.
                    modifier = if (bubble === hint) GlanceModifier.fillMaxSize().clickable(actionRunCallback<GiftCallback>(), rippleOverride = R.drawable.no_ripple) else GlanceModifier.fillMaxSize(),
                )
            }
        }
        At(plan.buttons, low = plan.cares != Cares.One && plan.cares != Cares.Column) { CareButtons(p, plan, room, canHide = places != null) }
    }
}

/**
 * Puts something at an exact place on the widget. Taps beside it go through to what's behind. What stands on
 * the floor goes by the [low] edge: some home screens draw a widget a little shorter than they say, and
 * measured from the top its bottom would be cut off.
 */
@Composable
private fun At(spot: Spot, low: Boolean = false, content: @Composable () -> Unit) {
    val whole = GlanceModifier.fillMaxSize()
    Box(
        modifier = if (low) whole.padding(start = spot.x.dp, bottom = (LocalSize.current.height.value - spot.bottom).coerceAtLeast(0f).dp)
        else whole.padding(start = spot.x.dp, top = spot.y.coerceAtLeast(0f).dp),
        contentAlignment = if (low) Alignment.BottomStart else Alignment.TopStart,
    ) {
        Box(modifier = GlanceModifier.width(spot.w.dp).height(spot.h.dp), contentAlignment = Alignment.TopStart, content = content)
    }
}

/** The boxes, cups or pots of hide and seek. The ones you looked in stand open. */
@Composable
private fun HidingPlaces(pet: Pet, game: Hiding, places: List<Spot>) {
    val word = pet.species.hidesIn.word
    Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
        places.forEachIndexed { i, spot ->
            val open = i in game.looked
            val tap = GlanceModifier.fillMaxSize().semantics { contentDescription = if (open) "Empty $word ${i + 1}" else "Look in $word ${i + 1}" }
            At(spot, low = true) {
                Box(
                    modifier = if (open) tap else tap.clickable(actionRunCallback<SeekCallback>(actionParametersOf(SeekCallback.PLACE to i)), rippleOverride = R.drawable.no_ripple),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Image(
                        provider = ImageProvider(PetArt.of(pet.species.hidesIn, open)),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier.size(minOf(spot.w, spot.h).dp),
                    )
                }
            }
        }
    }
}

/** A home of the pet's own, such as the fish bowl. It stands in the room, or on the plain card. */
@Composable
private fun OwnHome(scene: Scene, decor: Decor?) {
    Filling(scene.picture)
    if (decor != null && scene.picture == R.drawable.pet_tank) Filling(decor.onBowl)
}

/** A picture stretched over the whole of its place. */
@Composable
private fun Filling(picture: Int, scale: ContentScale = ContentScale.FillBounds, modifier: GlanceModifier = GlanceModifier.fillMaxSize()) =
    Image(provider = ImageProvider(picture), contentDescription = null, contentScale = scale, modifier = modifier)

/** The floor, the [rug] under the pet, the window and a holiday's decorations. [corner] is whether its big piece has room. */
@Composable
private fun Furniture(plan: PetPlan, room: Room, now: Long, zone: ZoneId, rug: Boolean, corner: Boolean) {
    val width = LocalSize.current.width.value
    val height = LocalSize.current.height.value
    val decor = room.decor
    val look = LocalPalette.current
    Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
        // Down behind the top of the floor, so no gap shows between them.
        if (decor != null) At(Spot(0f, 0f, width, plan.floor + 4)) { Filling(look.picture(decor.wall), ContentScale.Crop) }
        At(Spot(0f, plan.floor, width, height - plan.floor), low = true) {
            Column(modifier = GlanceModifier.fillMaxSize()) {
                if (decor != null) {
                    Filling(look.picture(decor.skirting), modifier = GlanceModifier.fillMaxWidth().height(7.dp))
                    Filling(look.picture(decor.floor), ContentScale.Crop, GlanceModifier.fillMaxWidth().defaultWeight())
                } else {
                    Spacer(GlanceModifier.fillMaxWidth().height(4.dp).background(room.skirting))
                    Spacer(GlanceModifier.fillMaxWidth().defaultWeight().background(room.floor))
                }
            }
        }
        if (decor != null) {
            Box(modifier = GlanceModifier.fillMaxSize().padding(top = plan.string.dp), contentAlignment = Alignment.TopStart) {
                Filling(look.picture(decor.string), ContentScale.Crop, GlanceModifier.fillMaxWidth().height(48.dp))
            }
            if (corner && plan.corner != null) At(plan.corner, low = true) { Filling(look.picture(decor.corner)) }
        }
        if (rug) {
            val side = plan.pet.w
            val edge = Spot(plan.pet.x + side * 0.08f, plan.pet.bottom - side * 0.14f, side * 0.84f, side * 0.17f)
            if (decor != null) {
                At(edge.copy(y = edge.y - side * 0.02f, h = side * 0.19f), low = true) { Filling(look.picture(decor.rug)) }
            } else {
                At(edge, low = true) { Rug(room.rugEdge) }
                At(Spot(edge.x + 3, edge.y + 3, edge.w - 6, edge.h - 6), low = true) { Rug(room.rug) }
            }
        }
        if (plan.window != null) {
            val hour = Instant.ofEpochMilli(now).atZone(zone).hour
            val day = hour in 7 until 19
            val views = decor?.window ?: (R.drawable.pet_window_day to R.drawable.pet_window_night)
            At(plan.window) { Filling(if (day) views.first else views.second) }
        }
    }
}

@Composable
private fun Rug(color: ColorProvider) = Image(
    provider = ImageProvider(R.drawable.pet_rug), contentDescription = null, contentScale = ContentScale.FillBounds,
    colorFilter = ColorFilter.tint(color), modifier = GlanceModifier.fillMaxSize(),
)

/** The last gifts you picked up. A tap opens the album. */
@Composable
private fun GiftShelf(gifts: List<Gift>, room: Room, board: Boolean) {
    Column(
        modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(PetAlbumActivity.open(LocalContext.current)))
            .semantics { contentDescription = "Open the gift album" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.Bottom) {
            gifts.forEach { gift ->
                Image(ImageProvider(PetArt.of(gift)), contentDescription = null, modifier = GlanceModifier.padding(horizontal = 2.dp).width(38.dp).height(34.dp))
            }
        }
        if (board) Spacer(GlanceModifier.fillMaxWidth().height(7.dp).cornerRadius(4.dp).background(room.shelf))
    }
}

/** The name and how the pet is doing. A tap opens the album. */
@Composable
private fun NameAndLine(pet: Pet, plan: PetPlan, room: Room, now: Long, zone: ZoneId, game: Hiding?, line: Boolean) {
    Column(modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(PetAlbumActivity.open(LocalContext.current))).padding(top = 10.dp)) {
        Text(pet.name, style = TextStyle(color = room.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        if (line) {
            // About 5.8 dp a letter. Without room for all of it, it leaves out the days.
            val whole = if (game != null) hidingLine(pet, game) else petLine(pet, now, zone)
            val fits = plan.name.w >= whole.length * 5.8f * textScale()
            Text(if (fits || game != null) whole else petLine(pet, now, zone, short = true), style = TextStyle(color = room.soft, fontSize = 12.sp), maxLines = 1)
        }
    }
}

/** How far the pet is through this stage. */
@Composable
private fun GrowthBar(grown: Float, width: Float, room: Room) {
    Box(modifier = GlanceModifier.fillMaxSize().cornerRadius(3.dp).background(room.button), contentAlignment = Alignment.CenterStart) {
        if (grown > 0) Spacer(GlanceModifier.width((width * grown).dp).fillMaxHeight().cornerRadius(3.dp).background(room.grown))
    }
}

/** What the pet runs after, in widget_pet_play. */
private fun chaseView(chase: Chase): Int = when (chase) {
    Chase.Butterfly -> R.id.pet_butterfly
    Chase.Bubble -> R.id.pet_bubble
}

/** The drawn move just after a tap. The launcher plays it once and it ends on a still pet. */
private fun moveViews(context: Context, pet: Pet, move: PetMove, frames: List<Int>, mood: Mood): RemoteViews {
    val views = RemoteViews(context.packageName, PetMoves.layout(move))
    views.setContentDescription(R.id.pet_move, "${pet.name}, ${moodWords[mood]}")
    views.setImageViewResource(R.id.pet_first, frames.first())
    frames.forEachIndexed { i, frame -> views.setImageViewResource(PetMoves.FRAME_VIEWS[i], frame) }
    views.setImageViewResource(R.id.pet_main, if (PetMoves.endsOnMood(move)) PetArt.of(pet.species, pet.stage, mood) else frames.last())
    if (move == PetMove.Run) {
        Chase.entries.forEach { views.setViewVisibility(chaseView(it), if (it == pet.species.chases) View.VISIBLE else View.GONE) }
    }
    return views
}

@Composable
private fun Sprite(pet: Pet, mood: Mood, now: Long, spot: Spot, width: Float) {
    val move = pet.justMoved(now)
    if (move != null) {
        val frames = PetMoves.frames(pet.species, pet.stage, move)
        // Wider than the picture where there's space, so the pet has room to run, and still centred on it.
        val middle = spot.x + spot.w / 2
        val half = minOf(middle, width - middle, spot.w * 0.75f)
        At(Spot(middle - half, spot.y, half * 2, spot.h), low = true) {
            AndroidRemoteViews(moveViews(LocalContext.current, pet, move, frames, mood), modifier = GlanceModifier.fillMaxSize())
        }
        return
    }
    At(spot, low = true) {
        // Bottom centre of its box, whatever the size of the picture file.
        Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Image(
                provider = ImageProvider(PetArt.of(pet.species, pet.stage, mood)),
                contentDescription = "${pet.name}, ${moodWords[mood]}",
                contentScale = ContentScale.Fit,
                modifier = GlanceModifier.size(spot.w.dp),
            )
        }
    }
}

private fun careAction(what: Care, canHide: Boolean) =
    actionRunCallback<CareCallback>(actionParametersOf(CareCallback.CARE to what.name, CareCallback.CAN_HIDE to canHide))

/** How much larger than normal the phone's text is set, so the rows around it can grow with it. */
@Composable
private fun textScale(): Float = LocalContext.current.resources.configuration.fontScale.coerceAtLeast(1f)

@Composable
private fun CareButtons(pet: Pet, plan: PetPlan, room: Room, canHide: Boolean) {
    when (plan.cares) {
        Cares.One -> CareButton(pet, pet.mostNeeded(pet.savedAt), room, canHide, GlanceModifier.fillMaxSize()) { Ring(pet, it, room) }
        Cares.Column, Cares.Pills -> Column(modifier = GlanceModifier.fillMaxSize()) {
            Care.entries.forEachIndexed { i, c ->
                if (i > 0) Spacer(GlanceModifier.height(((plan.buttons.h - RING * 3) / 2).dp))
                if (plan.cares == Cares.Pills) Pill(pet, c, room, canHide, GlanceModifier.fillMaxWidth())
                else CareButton(pet, c, room, canHide, GlanceModifier.size(RING.dp)) { Ring(pet, it, room) }
            }
        }
        Cares.PillRow -> Row(modifier = GlanceModifier.fillMaxSize()) {
            Care.entries.forEachIndexed { i, c ->
                if (i > 0) Spacer(GlanceModifier.width(6.dp))
                Pill(pet, c, room, canHide, GlanceModifier.defaultWeight())
            }
        }
        Cares.Row, Cares.NamedRow, Cares.Beside -> Row(modifier = GlanceModifier.fillMaxSize()) {
            Care.entries.forEach { c ->
                CareButton(pet, c, room, canHide, GlanceModifier.defaultWeight().fillMaxHeight()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Ring(pet, it, room, minOf(RING, plan.buttons.w / 3 - 1))
                        if (plan.buttons.h > RING) {
                            Text(it.label, style = TextStyle(color = room.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** The tap target for Feed, Play or Clean. It says how full that need is. */
@Composable
private fun CareButton(pet: Pet, what: Care, room: Room, canHide: Boolean, modifier: GlanceModifier, content: @Composable (Care) -> Unit) {
    val label = "${what.label} ${pet.name}, ${needWords[what]} ${pet.level(what).toInt()} out of 100"
    Box(
        modifier = modifier.clickable(careAction(what, canHide)).semantics { contentDescription = label },
        contentAlignment = Alignment.TopCenter,
    ) { content(what) }
}

private val needWords = mapOf(Care.Feed to "food", Care.Play to "fun", Care.Clean to "clean")

/** A round button. The ring round it shows how full the need is, and is red when it's low. */
@Composable
private fun Ring(pet: Pet, what: Care, room: Room, size: Float = RING) {
    val context = LocalContext.current
    val icon = when (what) {
        Care.Feed -> R.drawable.pet_care_feed
        Care.Play -> R.drawable.pet_care_play
        Care.Clean -> R.drawable.pet_care_clean
    }
    val whole = GlanceModifier.size(size.dp)
    Box(modifier = whole) {
        Image(ImageProvider(R.drawable.pet_disc), null, whole, colorFilter = ColorFilter.tint(room.button))
        Image(ImageProvider(R.drawable.pet_track), null, whole, colorFilter = ColorFilter.tint(room.track))
        Image(ImageProvider(ringArc(pet.level(what), context.resources.displayMetrics.density)), null, whole, colorFilter = ColorFilter.tint(room.ring(pet, what)))
        Image(ImageProvider(icon), null, whole)
    }
}

/** The full part of a ring, clockwise from the top. White, so the launcher can tint it for light or dark. */
private fun ringArc(level: Double, density: Float): Bitmap {
    val px = (RING * density).toInt().coerceIn(48, 192)
    val scale = px / RING
    val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4 * scale
        strokeCap = Paint.Cap.ROUND
        color = android.graphics.Color.WHITE
    }
    val edge = 3.5f * scale
    if (level >= 1) Canvas(bitmap).drawArc(edge, edge, px - edge, px - edge, -90f, (level * 3.6).toFloat().coerceAtMost(360f), false, paint)
    return bitmap
}

/** A wide button: the ring, the word and the number. */
@Composable
private fun Pill(pet: Pet, what: Care, room: Room, canHide: Boolean, modifier: GlanceModifier) {
    CareButton(pet, what, room, canHide, modifier.height(RING.dp).cornerRadius(24.dp).background(room.button)) {
        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Ring(pet, it, room)
            Column(modifier = GlanceModifier.padding(start = 4.dp)) {
                Text(it.label, style = TextStyle(color = room.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                Text("${pet.level(it).toInt()}%", style = TextStyle(color = room.soft, fontSize = 12.sp), maxLines = 1)
            }
        }
    }
}
