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
import com.thangkieu.purrlook.core.GameMode
import com.thangkieu.purrlook.core.Grid
import com.thangkieu.purrlook.core.TicTacToe
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.TicTacWidget
import com.thangkieu.purrlook.widgets.TicTacWidgetReceiver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestName

/** A tic-tac-toe widget in a real widget host, played by tapping it. */
class TicTacWidgetTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val manager = AppWidgetManager.getInstance(ctx)
    private lateinit var host: AppWidgetHost
    private lateinit var view: AppWidgetHostView
    private var id = 0

    @get:Rule
    val test = TestName()

    /** The 2×2 test gets a 2×2 widget and the 6×6 one a 4×4; the rest get the smallest size with the words beside the board. */
    @Before
    fun setUp() = when {
        test.methodName.startsWith("twoByTwo") -> place(SMALL_W, SMALL_H)
        test.methodName.startsWith("sixBySix") -> place(BIG_W, BIG_H)
        else -> place(WIDTH, HEIGHT)
    }

    private fun place(width: Int, height: Int) {
        inst.runOnMainSync {
            host = AppWidgetHost(ctx, 4545)
            host.startListening()
        }
        id = host.allocateAppWidgetId()
        assertTrue(
            "Couldn't place a widget",
            manager.bindAppWidgetIdIfAllowed(id, ComponentName(ctx, TicTacWidgetReceiver::class.java)),
        )
        // The smallest size the widget can be resized to, where every tap target must still be 48dp.
        manager.updateAppWidgetOptions(id, Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
        })
        val activity = inst.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        inst.runOnMainSync {
            view = host.createView(ctx, id, manager.getAppWidgetInfo(id))
            view.setPadding(0, 0, 0, 0)
            activity.addContentView(view, FrameLayout.LayoutParams(px(width), px(height)))
        }
    }

    @After
    fun tearDown() {
        inst.runOnMainSync { host.deleteAppWidgetId(id); host.stopListening() }
        runBlocking { Store.update(ctx) { it.withoutWidgets(listOf(id)) } }
    }

    private fun px(dp: Int) = Math.round(dp * ctx.resources.displayMetrics.density)

    private fun start(mode: GameMode, grid: Grid = Grid.Three) {
        // A new widget starts on an empty 3×3 board. Glance can miss a change made while it draws that first board.
        waitFor("the new widget's first board") { squares("empty") == 9 }
        runBlocking {
            Store.update(ctx) { it.withGame(id) { TicTacToe(mode, grid.empty()) } }
            TicTacWidget().updateAll(ctx)
        }
    }

    private fun saved(): TicTacToe = runBlocking { Store.get(ctx).gameFor(id) }

    private fun <T> onMain(read: () -> T): T {
        var out: Result<T>? = null
        inst.runOnMainSync { out = runCatching(read) }
        return out!!.getOrThrow()
    }

    private fun walk(v: View, out: MutableList<View>) {
        out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), out)
    }

    private fun all(): List<View> = mutableListOf<View>().also { walk(view, it) }.filter { it.isShown }
    private fun texts(): List<String> = onMain { all().filterIsInstance<TextView>().map { it.text.toString() } }
    private fun named(name: String): View? = all().firstOrNull { it.contentDescription?.toString() == name }
    private fun squares(end: String): Int = onMain { all().count { it.contentDescription?.startsWith("Row ") == true && it.contentDescription.endsWith(end) } }

    private fun waitFor(what: String, check: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            if (check()) return
            Thread.sleep(100)
        }
        val names = onMain { all().mapNotNull { it.contentDescription } }
        Log.i("TicTacWidgetTest", "Gave up waiting for $what; texts=${texts()} names=$names")
        throw AssertionError("Never saw $what; texts=${texts()} names=$names")
    }

    /** The view that takes the tap for [name]: Glance puts the click on a parent of the view with the name. */
    private fun target(name: String): View? {
        var v: View? = named(name)
        while (v != null && v !== view && !v.hasOnClickListeners()) v = v.parent as? View
        return v?.takeIf { it !== view }
    }

    private fun tap(name: String) = assertTrue("$name takes a tap", onMain { target(name)?.performClick() == true })

    private fun tapSquare(square: Int) {
        val n = saved().grid.side
        val name = "Row ${square / n + 1}, column ${square % n + 1}, empty"
        waitFor(name) { onMain { named(name) != null } }
        tap(name)
        waitFor("a move on $square") { saved().board[square] != null && onMain { named(name) == null } }
    }

    @Test
    fun twoPlayersPlayToAWinAndStartAgain() {
        start(GameMode.Two)
        waitFor("X's turn") { "X's turn" in texts() && squares("empty") == 9 }
        val targets = onMain { all().filter { it !== view && it.hasOnClickListeners() }.map { it.width to it.height } }
        assertEquals("nine squares and New game take taps", 10, targets.size)
        assertTrue("every tap target is 48dp (${px(48)}px): $targets", targets.all { (w, h) -> w >= px(48) - 1 && h >= px(48) - 1 })
        val tile = onMain { named("Row 2, column 2, empty")!!.let { it.width to it.height } }
        assertEquals("squares are square", tile.first, tile.second)

        tapSquare(0)
        waitFor("O's turn") { "O's turn" in texts() }
        listOf(3, 1, 4, 2).forEach(::tapSquare)
        waitFor("X wins") { "X wins" in texts() && "X 1 · O 0 · D 0" in texts() }
        assertEquals("three squares highlighted", 3, squares("winning square"))
        assertTrue("no square takes a tap after the end", onMain { target("Row 3, column 3, empty") == null })

        tap("New game")
        waitFor("O starting the next game") { "O's turn" in texts() && squares("empty") == 9 && "X 1 · O 0 · D 0" in texts() }
    }

    @Test
    fun thePhoneRepliesToATap() {
        start(GameMode.Hard)
        waitFor("Your turn") { "Your turn" in texts() && squares("empty") == 9 }
        tapSquare(4)
        waitFor("your move and the reply") { squares(", X") == 1 && squares(", O") == 1 && "Your turn" in texts() }
        tap("New game")
        waitFor("the phone's opening move") { squares(", X") == 0 && squares(", O") == 1 }
    }

    /** A 2×2 widget: the board alone, still 48dp squares, and a tap on the board after the end starts again. */
    @Test
    fun twoByTwoShowsTheBoardAlone() {
        start(GameMode.Two)
        waitFor("the board alone") { squares("empty") == 9 && "X's turn" !in texts() && "New game" !in texts() }
        val targets = onMain { all().filter { it !== view && it.hasOnClickListeners() }.map { it.width to it.height } }
        assertEquals("nine squares take taps", 9, targets.size)
        assertTrue("every square is 48dp (${px(48)}px): $targets", targets.all { (w, h) -> w >= px(48) - 1 && h >= px(48) - 1 })
        listOf(0, 3, 1, 4, 2).forEach(::tapSquare)
        waitFor("the end label") { texts().any { it == "X wins · Play again" } }
        tap("New game")
        waitFor("a fresh board") { squares("empty") == 9 && texts().none { it.endsWith("Play again") } }
        assertEquals("the score still counts", 1, saved().xWins)
    }

    /** 6×6 on a 4×4 widget: 36 squares of 48dp, and four in a row wins. */
    @Test
    fun sixBySixIsPlayedToFourInARow() {
        start(GameMode.Two, Grid.Six)
        waitFor("36 empty squares") { "X's turn" in texts() && squares("empty") == 36 }
        val targets = onMain { all().filter { it !== view && it.hasOnClickListeners() }.map { it.width to it.height } }
        assertEquals("36 squares and New game take taps", 37, targets.size)
        assertTrue("every tap target is 48dp (${px(48)}px): $targets", targets.all { (w, h) -> w >= px(48) - 1 && h >= px(48) - 1 })
        listOf(0, 6, 1, 7, 2, 8).forEach(::tapSquare)
        waitFor("no winner at three, and the last move marked") { "X's turn" in texts() && squares("O, last move") == 1 }
        tapSquare(3)
        waitFor("X wins") { "X wins" in texts() && squares("winning square") == 4 }
    }

    /** 6×6 on a widget too small for it: no squares to mis-tap, only a line that asks for a bigger widget. */
    @Test
    fun twoByTwoAsksForMoreRoomForSixBySix() {
        start(GameMode.Two, Grid.Six)
        waitFor("the line that asks for more room") { ctx.getString(R.string.tictac_too_small) in texts() && squares("empty") == 0 }
    }

    @Test
    fun removingTheWidgetForgetsItsGame() {
        start(GameMode.Two)
        inst.runOnMainSync { host.deleteAppWidgetId(id) }
        waitFor("the game to be forgotten") { runBlocking { id !in Store.get(ctx).games } }
    }

    private companion object {
        const val WIDTH = 168
        const val HEIGHT = 220
        const val BIG_W = 312
        const val BIG_H = 364
        const val SMALL_W = 170
        const val SMALL_H = 180
    }
}
