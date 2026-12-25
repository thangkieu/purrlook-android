package com.thangkieu.purrlook

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.glance.appwidget.updateAll
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.purrlook.core.Chase
import com.thangkieu.purrlook.core.Hiding
import com.thangkieu.purrlook.core.Pet
import com.thangkieu.purrlook.core.PetMove
import com.thangkieu.purrlook.core.PetTalk
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.PetClock
import com.thangkieu.purrlook.widgets.PetWidget
import com.thangkieu.purrlook.widgets.PetWidgetReceiver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pet widget in a real widget host: its parts show, and Feed feeds the pet. */
class PetWidgetTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val manager = AppWidgetManager.getInstance(ctx)
    private lateinit var host: AppWidgetHost
    private lateinit var view: AppWidgetHostView
    private var id = 0

    private fun options(width: Int, height: Int) = Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
    }

    private fun place(width: Int, height: Int, food: Double, careDays: Int = 0, species: Species = Species.Cat) {
        inst.runOnMainSync {
            host = AppWidgetHost(ctx, 4646)
            host.startListening()
        }
        id = host.allocateAppWidgetId()
        val now = System.currentTimeMillis()
        runBlocking {
            Store.update(ctx) { st ->
                st.copy(
                    pets = st.pets + (species to Pet(species, "Miu", food = food, fun_ = 60.0, clean = 70.0, savedAt = now, careDays = careDays)),
                    widgetPet = st.widgetPet + (id to species),
                )
            }
        }
        assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(ctx, PetWidgetReceiver::class.java)))
        manager.updateAppWidgetOptions(id, options(width, height))
        val activity = inst.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        inst.runOnMainSync {
            view = host.createView(ctx, id, manager.getAppWidgetInfo(id))
            activity.addContentView(view, FrameLayout.LayoutParams(px(width), px(height)))
        }
        runBlocking { PetWidget().updateAll(ctx) }
    }

    @After
    fun tearDown() {
        inst.runOnMainSync { host.deleteAppWidgetId(id); host.stopListening() }
        runBlocking { Store.update(ctx) { it.withoutWidgets(listOf(id)) } }
    }

    private fun px(dp: Int) = Math.round(dp * ctx.resources.displayMetrics.density)

    private fun <T> onMain(read: () -> T): T {
        var out: Result<T>? = null
        inst.runOnMainSync { out = runCatching(read) }
        return out!!.getOrThrow()
    }

    private fun all(): List<View> {
        val out = mutableListOf<View>()
        fun walk(v: View) {
            out += v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(view)
        return out.filter { it.isShown }
    }

    private fun texts() = onMain { all().filterIsInstance<TextView>().map { it.text.toString() } }
    private fun names() = onMain { all().mapNotNull { it.contentDescription?.toString() } }

    private fun waitFor(what: String, check: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            if (check()) return true
            Thread.sleep(150)
        }
        Log.i(TAG, "Gave up waiting for $what; texts=${texts()} names=${names()}")
        return false
    }

    @Test
    fun largeShowsEverythingAndFeedFeeds() {
        place(300, 340, food = 30.0)
        assertTrue("large widget never showed everything", waitFor("large") {
            val t = texts(); val n = names()
            "Miu" in t && "Feed" in t && "Play" in t && "Clean" in t && n.any { it.startsWith("Feed Miu, food 2") && it.endsWith("out of 100") } && n.any { it.startsWith("Miu, ") }
        })
        val targets = onMain { all().filter { it !== view && it.hasOnClickListeners() }.map { it.height } }
        assertTrue("buttons are at least 48dp: $targets", targets.size >= 3 && targets.all { it >= px(48) - 1 })
        val feed = onMain {
            var v: View? = all().firstOrNull { it.contentDescription?.startsWith("Feed Miu") == true }
            while (v != null && v !== view && !v.hasOnClickListeners()) v = v.parent as? View
            v
        }
        assertTrue("Feed takes a tap", onMain { feed?.performClick() == true })
        assertTrue("fed", waitFor("fed") { runBlocking { Store.get(ctx).pets[Species.Cat]!!.food } > 60 })
        assertTrue("eating picture", waitFor("eating") { names().contains("Miu, eating") })
        Log.i(TAG, "after feed: ${names()}")
    }

    @Test
    fun smallShowsTheLowestNeedAndATapOnThePetStrokesIt() {
        place(160, 168, food = 20.0)
        assertTrue("small widget never showed its one button", waitFor("small") {
            val n = names()
            "Miu" in texts() && "Stroke Miu" in n && n.any { it.startsWith("Feed Miu") } && n.none { it.startsWith("Play Miu") || it.startsWith("Clean Miu") }
        })
        assertTrue("the button takes a tap", tapOn(names().first { it.startsWith("Feed Miu") }))
        assertTrue("fed", waitFor("fed") { runBlocking { Store.get(ctx).pets[Species.Cat]!!.food } > 50 })
        assertTrue("eating picture", waitFor("eating") { names().contains("Miu, eating") })
        assertTrue("another need is the lowest now", waitFor("next need") { names().any { it.startsWith("Play Miu") || it.startsWith("Clean Miu") || it.startsWith("Feed Miu, food 5") || it.startsWith("Feed Miu, food 6") } })
        val fun_ = runBlocking { Store.get(ctx).pets[Species.Cat]!!.fun_ }
        assertTrue("the pet takes a tap", tapOn("Stroke Miu"))
        if (!Pet.asleep(System.currentTimeMillis(), java.time.ZoneId.systemDefault())) {
            assertTrue("stroked", waitFor("stroked") { runBlocking { Store.get(ctx).pets[Species.Cat]!!.fun_ } > fun_ })
        }
    }

    @Test
    fun everySizeShowsWhatItHasRoomFor() {
        val sizes = listOf(160, 244, 328).flatMap { w -> listOf(168, 260, 352).map { h -> w to h } }
        place(sizes[0].first, sizes[0].second, food = 60.0, careDays = 5)
        for ((w, h) in sizes) {
            manager.updateAppWidgetOptions(id, options(w, h))
            inst.runOnMainSync { view.layoutParams = view.layoutParams.apply { width = px(w); height = px(h) } }
            runBlocking { PetWidget().updateAll(ctx) }
            val buttons = if (w == 160 && h == 168) 1 else 3
            assertTrue("$w x $h", waitFor("$w x $h") {
                names().count { it.endsWith("out of 100") } == buttons && ("Open the gift album" in names()) == (h == 352) &&
                    texts().count { it.endsWith("%") } == (if (w == 328 && h > 168) 3 else 0)
            })
        }
    }

    @Test
    fun aTapPlaysAMoveThenThePetIsStillAgain() {
        place(300, 340, food = 60.0, careDays = 5)
        assertTrue("large widget never showed", waitFor("large") { "Play" in texts() })
        fun moving() = onMain { all().any { it.id == R.id.pet_move } }
        assertTrue("still before a tap", !moving())
        listOf("Feed" to "eating", "Play" to "playing", "Clean" to "happy").forEach { (button, word) ->
            // Play sometimes hides the pet instead of moving it, but never after the box: that game has its own test.
            if (button == "Play") runBlocking { Store.update(ctx) { st -> st.withPet(Species.Cat) { it.copy(lastMove = PetMove.Box) } } }
            val target = onMain {
                var v: View? = all().firstOrNull { it.contentDescription?.startsWith("$button Miu") == true }
                while (v != null && v !== view && !v.hasOnClickListeners()) v = v.parent as? View
                v
            }
            assertTrue("$button takes a tap", onMain { target?.performClick() == true })
            assertTrue("$button moves the pet", waitFor("$button move") { moving() && "Miu, $word" in names() })
            assertTrue("$button plays its move", waitFor("$button plays") { onMain { view.findViewById<View>(R.id.pet_main)?.animation != null } })
            assertTrue("still again after $button", waitFor("still after $button") { !moving() })
        }
    }

    @Test
    fun aPuppyPlaysAMoveWhenItIsFed() {
        place(300, 340, food = 30.0, species = Species.Dog)
        assertTrue("large widget never showed", waitFor("large") { "Feed" in texts() })
        val feed = onMain {
            var v: View? = all().firstOrNull { it.contentDescription?.startsWith("Feed Miu") == true }
            while (v != null && v !== view && !v.hasOnClickListeners()) v = v.parent as? View
            v
        }
        assertTrue("Feed takes a tap", onMain { feed?.performClick() == true })
        assertTrue("it moves", waitFor("move") { onMain { all().any { it.id == R.id.pet_move } } })
        assertTrue("eating picture", names().contains("Miu, eating"))
    }

    @Test
    fun everyPetShowsAndChasesItsOwnThing() {
        place(300, 340, food = 60.0)
        assertTrue("large widget never showed", waitFor("large") { "Play" in texts() })
        for (species in Species.entries) {
            val name = "My ${species.label}"
            // Play picks one of its moves at random, so this starts the run itself.
            fun show(move: PetMove?) = runBlocking {
                Store.update(ctx) { st ->
                    val now = System.currentTimeMillis()
                    st.copy(
                        pets = st.pets + (species to Pet(species, name, savedAt = now, lastMove = move, lastMoveAt = now)),
                        widgetPet = st.widgetPet + (id to species),
                    )
                }
                PetClock.touch()
                PetWidget().updateAll(ctx)
            }
            show(null)
            assertTrue("$species shows", waitFor("$species") { names().any { it.startsWith("$name, ") } })
            show(PetMove.Run)
            assertTrue("$species plays", waitFor("$species run") { "$name, playing" in names() })
            val chased = onMain { all().map { it.id }.filter { it == R.id.pet_butterfly || it == R.id.pet_bubble } }
            assertEquals("$species chases", listOf(if (species.chases == Chase.Bubble) R.id.pet_bubble else R.id.pet_butterfly), chased)
        }
    }

    @Test
    fun hideAndSeekOpensBoxesUntilThePetPopsOut() {
        place(300, 340, food = 60.0)
        assertTrue("large widget never showed", waitFor("large") { "Play" in texts() })
        // Play starts the game only now and then, so this starts it itself.
        val now = System.currentTimeMillis()
        if (Pet.asleep(now, java.time.ZoneId.systemDefault())) return
        runBlocking {
            Store.update(ctx) { st -> st.withPet(Species.Cat) { it.copy(hiding = Hiding(place = 1, since = now), lastMove = null) } }
            PetClock.touch()
            PetWidget().updateAll(ctx)
        }
        assertTrue("three boxes and no pet", waitFor("boxes") { names().count { it.startsWith("Look in box") } == 3 && "Stroke Miu" !in names() })
        assertTrue("the first box takes a tap", tapOn("Look in box 1"))
        assertTrue("it's empty", waitFor("empty") { "Empty box 1" in names() && "Not there. Try again" in texts() })
        assertTrue("the second box takes a tap", tapOn("Look in box 2"))
        assertTrue("the pet pops out", waitFor("pop") { onMain { all().any { it.id == R.id.pet_move } } && "You found me!" in texts() })
        assertTrue("back as usual", waitFor("usual") { "Stroke Miu" in names() && names().none { it.contains(" box ") } })
    }

    @Test
    fun largerTextIsNotCutOff() {
        fun shell(command: String) = inst.uiAutomation.executeShellCommand(command).use { java.io.FileInputStream(it.fileDescriptor).readBytes() }
        shell("settings put system font_scale 1.3")
        try {
            assertTrue("larger text is on", waitFor("font scale") { ctx.resources.configuration.fontScale > 1.2f })
            place(300, 340, food = 60.0, careDays = 5)
            assertTrue("large widget never showed", waitFor("large") { "Clean" in texts() })
            val cut = onMain {
                all().filterIsInstance<TextView>().filter { t ->
                    val seen = android.graphics.Rect()
                    val needs = (t.layout?.height ?: 0) + t.totalPaddingTop + t.totalPaddingBottom
                    !t.getLocalVisibleRect(seen) || seen.height() < needs
                }.map { "${it.text}: ${it.height} of ${it.layout?.height}" }
            }
            assertTrue("cut off: $cut", cut.isEmpty())
        } finally {
            shell("settings put system font_scale 1.0")
        }
    }

    private fun tapOn(description: String): Boolean = onMain {
        var v: View? = all().firstOrNull { it.contentDescription?.toString() == description }
        while (v != null && v !== view && !v.hasOnClickListeners()) v = v.parent as? View
        v?.performClick() == true
    }

    @Test
    fun aTapOnThePetStrokesItAndATapOnTheGiftKeepsIt() {
        place(300, 340, food = 60.0, careDays = 5)
        runBlocking {
            Store.update(ctx) { st -> st.copy(gifts = emptyMap(), treatYear = emptyMap()).withPet(Species.Cat) { it.copy(goodDays = listOf("2026-01-01")) } }
            PetWidget().updateAll(ctx)
        }
        assertTrue("large widget never showed", waitFor("large") { "Stroke Miu" in names() })
        val asleep = Pet.asleep(System.currentTimeMillis(), java.time.ZoneId.systemDefault())
        if (!asleep) {
            assertTrue("a gift waits", waitFor("gift") { names().any { it.startsWith("Pick up the ") } })
            assertTrue("a bubble says to tap it", "For you! Tap me" in names())
            assertTrue("the gift takes a tap", tapOn(names().first { it.startsWith("Pick up the ") }))
            assertTrue("it says what you found", waitFor("found") { texts().any { it.startsWith("You found: ") } })
            assertTrue("a bubble says it's saved", "Saved!" in names() && "For you! Tap me" !in names())
            assertTrue("it's in the album", runBlocking { Store.get(ctx).gifts.values.sum() } == 1)
            assertTrue("still after the gift", waitFor("still") { onMain { all().none { it.id == R.id.pet_move } } })
        } else {
            assertTrue("no gift while it sleeps", names().none { it.startsWith("Pick up the ") })
        }
        assertTrue("the pet takes a tap", tapOn("Stroke Miu"))
        val word = if (asleep) "asleep" else "happy"
        assertTrue("it moves", waitFor("stroke") { onMain { all().any { it.id == R.id.pet_move } } && "Miu, $word" in names() })
        assertTrue("it asks something", waitFor("question") { names().any { it in PetTalk.all } })
        assertTrue("still again", waitFor("still again") { onMain { all().none { it.id == R.id.pet_move } } })
        assertTrue("the question goes away", waitFor("question over") { names().none { it in PetTalk.all } })
    }

    companion object {
        private const val TAG = "PetWidgetTest"
    }
}
