package com.thangkieu.purrlook.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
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
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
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
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.Grid
import com.thangkieu.purrlook.core.Mark
import com.thangkieu.purrlook.core.TicTacToe
import com.thangkieu.purrlook.data.Store

/** Tic-tac-toe, played on the widget itself. Each widget keeps its own game and score. */
class TicTacWidget : GlanceAppWidget() {
    // Exact, so the grid is as big as the widget's real size allows and stays square.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = runCatching { GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrDefault(-1)
        val first = Store.get(context)
        provideContent {
            val state by Store.data(context).collectAsState(initial = first)
            CompositionLocalProvider(LocalPalette provides Palette(state.lookFor(widgetId), state.backdropFor(widgetId))) {
                TicTacContent(state.gameFor(widgetId))
            }
        }
    }
}

class TicTacWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TicTacWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        forget(context, appWidgetIds)
    }
}

/** A tap on an empty square. Against the phone, its reply is saved and drawn together with your move. */
class PlayCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val square = parameters[SQUARE] ?: return
        change(context, glanceId) { it.play(square) }
    }

    companion object {
        val SQUARE = ActionParameters.Key<Int>("square")
    }
}

class NewGameCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        change(context, glanceId) { it.newGame() }
}

private suspend fun change(context: Context, glanceId: GlanceId, move: (TicTacToe) -> TicTacToe) {
    val id = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
    Store.update(context) { it.withGame(id, move) }
    TicTacWidget().update(context, glanceId)
}

/** The line above the grid: whose turn it is, who won, or a draw. */
internal fun gameStatus(game: TicTacToe): String = when {
    game.winner != null -> when {
        !game.mode.phone -> "${game.winner} wins"
        game.winner == Mark.X -> "You win!"
        else -> "Phone wins"
    }
    game.over -> "Draw"
    // The phone answers in the same step as your tap, so against it the turn on show is always yours.
    game.mode.phone -> "Your turn"
    else -> "${game.turn}'s turn"
}

/** The running score. [short] is for a narrow widget. */
internal fun gameScore(game: TicTacToe, short: Boolean): String = when {
    !game.mode.phone -> "X ${game.xWins} · O ${game.oWins} · ${if (short) "D" else "Draws"} ${game.draws}"
    short -> "W ${game.xWins} · L ${game.oWins} · D ${game.draws}"
    else -> "Won ${game.xWins} · Lost ${game.oWins} · Draws ${game.draws}"
}

internal fun markIcon(mark: Mark): Int = if (mark == Mark.X) R.drawable.ic_mark_x else R.drawable.ic_mark_o

// ---- Drawing ----

private const val PAD = 12
/** The least a tap target may be, and so the height of the New game button and the line it sits on. */
private const val TAP = 48
private const val GAP = 4
/** The least a square on the 6×6 board may be: 48dp needs 312dp across, which a few phones' 4×4 widgets just miss. */
private const val TAP_SIX = 44
/** The room the words and the button need when they sit beside the grid. */
private const val SIDE = 104

@Composable
private fun TicTacContent(game: TicTacToe) {
    val size = LocalSize.current
    val w = size.width.value - 2 * PAD
    val h = size.height.value - 2 * PAD
    val under = minOf(w, h - TAP - GAP)
    val beside = minOf(h, w - SIDE)
    // Too small for big enough squares beside the words: show the board alone, as 3×3 does on a 2×2 widget.
    val least = if (game.grid == Grid.Six) 6 * TAP_SIX else 3 * TAP
    if (maxOf(under, beside) < least) {
        val alone = minOf(size.width.value, size.height.value) - 2 * SMALL_PAD
        if (game.grid == Grid.Six && alone < least) TooSmall() else BoardOnly(game, alone)
        return
    }
    Box(
        modifier = GlanceModifier.fillMaxSize().background(Look.background).cornerRadius(24.dp).padding(PAD.dp),
        contentAlignment = Alignment.Center,
    ) {
        // A widget much wider than tall gets a bigger grid with the words beside it.
        if (beside > under) {
            Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Grid(game, beside)
                Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Words(game, short = w - beside < 170)
                    Spacer(GlanceModifier.height(8.dp))
                    NewGameButton(text = true)
                }
            }
        } else {
            Column(modifier = GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(modifier = GlanceModifier.fillMaxWidth().height(TAP.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = GlanceModifier.defaultWeight()) { Words(game, short = w < 280) }
                    NewGameButton(text = w >= 190)
                }
                Spacer(GlanceModifier.height(GAP.dp))
                Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.Center) {
                    Grid(game, under)
                }
            }
        }
    }
}

private const val SMALL_PAD = 8

/** The 6×6 board on a widget where its squares would be too small to tap. The game is kept meanwhile. */
@Composable
private fun TooSmall() {
    Box(
        modifier = GlanceModifier.fillMaxSize().background(Look.background).cornerRadius(24.dp).padding(PAD.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            LocalContext.current.getString(R.string.tictac_too_small),
            style = TextStyle(color = Look.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
        )
    }
}

/**
 * A small widget: the board fills the widget, with no words or score. When the game is over, a label says how it
 * ended, and a tap anywhere on the board starts the next game.
 */
@Composable
private fun BoardOnly(game: TicTacToe, side: Float) {
    var outer = GlanceModifier.fillMaxSize().background(Look.background).cornerRadius(24.dp).padding(SMALL_PAD.dp)
    if (game.over) {
        val label = LocalContext.current.getString(R.string.new_game)
        outer = outer.clickable(actionRunCallback<NewGameCallback>()).semantics { contentDescription = label }
    }
    Box(modifier = outer, contentAlignment = Alignment.Center) {
        Grid(game, side)
        if (game.over) {
            Box(modifier = GlanceModifier.fillMaxSize().padding(bottom = 4.dp), contentAlignment = Alignment.BottomCenter) {
                Box(
                    modifier = GlanceModifier.height(32.dp).cornerRadius(16.dp).background(Look.accent).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${gameStatus(game)} · Play again",
                        style = TextStyle(color = Look.onMark, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun Words(game: TicTacToe, short: Boolean) {
    Text(
        gameStatus(game),
        style = TextStyle(color = Look.text, fontSize = 15.sp, fontWeight = FontWeight.Bold),
        maxLines = 1,
    )
    val spoken = gameScore(game, short = false)
    Text(
        gameScore(game, short),
        style = TextStyle(color = Look.muted, fontSize = 12.sp),
        maxLines = 1,
        modifier = GlanceModifier.semantics { contentDescription = spoken },
    )
}

@Composable
private fun NewGameButton(text: Boolean) {
    val label = LocalContext.current.getString(R.string.new_game)
    val tap = GlanceModifier.height(TAP.dp).clickable(actionRunCallback<NewGameCallback>()).semantics { contentDescription = label }
    // The chip is drawn smaller than the 48dp that takes the tap.
    if (text) {
        Box(modifier = tap, contentAlignment = Alignment.Center) {
            Box(
                modifier = GlanceModifier.height(36.dp).cornerRadius(18.dp).background(Look.chip).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = TextStyle(color = Look.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            }
        }
    } else {
        Box(modifier = tap.width(TAP.dp), contentAlignment = Alignment.Center) {
            Box(modifier = GlanceModifier.size(36.dp).cornerRadius(18.dp).background(Look.chip), contentAlignment = Alignment.Center) {
                Image(
                    provider = ImageProvider(R.drawable.ic_refresh),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(Look.accent),
                    modifier = GlanceModifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun Grid(game: TicTacToe, side: Float) {
    val n = game.grid.side
    val square = (side / n).toInt().coerceAtLeast(1).dp
    val winning = game.winning
    Column {
        for (row in 0 until n) {
            Row {
                for (col in 0 until n) {
                    val i = row * n + col
                    Square(game, i, square, won = i in winning)
                }
            }
        }
    }
}

/** One square. The whole [size] takes the tap; the tile inside is drawn a little smaller, which makes the grid's gaps. */
@Composable
private fun Square(game: TicTacToe, index: Int, size: Dp, won: Boolean) {
    val mark = game.board[index]
    val six = game.grid == Grid.Six
    // On the big board the phone's reply is easy to miss, so the newest move gets a tile of its own colour.
    val newest = six && !won && index == game.last
    val n = game.grid.side
    val name = "Row ${index / n + 1}, column ${index % n + 1}, ${mark ?: "empty"}" +
        (if (won) ", winning square" else "") + (if (newest) ", last move" else "")
    var cell = GlanceModifier.size(size).padding(if (six) 2.dp else 3.dp).semantics { contentDescription = name }
    // Only an empty square in a game that is still on takes a tap.
    if (mark == null && !game.over) {
        cell = cell.clickable(actionRunCallback<PlayCallback>(actionParametersOf(PlayCallback.SQUARE to index)))
    }
    val ink = if (mark == Mark.O) Look.markO else Look.markX
    Box(modifier = cell) {
        Box(
            modifier = GlanceModifier.fillMaxSize().cornerRadius(if (six) 10.dp else 12.dp).background(if (won) ink else if (newest) Look.mark else Look.tag),
            contentAlignment = Alignment.Center,
        ) {
            if (mark != null) {
                Image(
                    provider = ImageProvider(markIcon(mark)),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(if (won) Look.onMark else ink),
                    modifier = GlanceModifier.size((size.value * 0.56f).dp),
                )
            }
        }
    }
}
