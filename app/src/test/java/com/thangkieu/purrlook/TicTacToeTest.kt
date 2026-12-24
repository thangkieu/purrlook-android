package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.FourInARow
import com.thangkieu.purrlook.core.GameMode
import com.thangkieu.purrlook.core.Grid
import com.thangkieu.purrlook.core.Mark
import com.thangkieu.purrlook.core.TicTacToe
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TicTacToeTest {
    private val two = TicTacToe(GameMode.Two)

    private fun TicTacToe.playAll(vararg squares: Int) = squares.fold(this) { g, s -> g.play(s) }

    private fun board(text: String) = text.map { c -> Mark.entries.firstOrNull { it.name == c.toString() } }

    /** Random numbers that always pick the [n]th choice, to steer the phone's reply. */
    private fun pick(n: Int) = object : Random() {
        override fun nextBits(bitCount: Int) = error("not used")
        override fun nextInt(until: Int) = n.coerceAtMost(until - 1)
    }

    @Test fun everyLineWinsForEitherMark() {
        assertEquals(8, Grid.Three.lines.toSet().size)
        for (mark in Mark.entries) for (line in Grid.Three.lines) {
            val game = two.copy(board = List(9) { if (it in line) mark else null })
            assertEquals(mark, game.winner)
            assertEquals(line.toSet(), game.winning)
            assertTrue(game.over)
            assertNull(game.turn)
        }
    }

    @Test fun aLastMoveCanWinOnTwoLines() {
        val game = two.copy(board = board("XXXXOOXOO"))
        assertEquals(setOf(0, 1, 2, 3, 6), game.winning)
    }

    @Test fun aFullBoardWithNoLineIsADraw() {
        val game = two.playAll(0, 1, 2, 4, 3, 5, 7, 6, 8)
        assertTrue(game.over)
        assertNull(game.winner)
        assertTrue(game.winning.isEmpty())
        assertEquals(listOf(0, 0, 1), listOf(game.xWins, game.oWins, game.draws))
    }

    @Test fun twoPlayersTakeTurns() {
        assertEquals(Mark.X, two.turn)
        val one = two.play(4)
        assertEquals(Mark.O, one.turn)
        assertEquals(Mark.O, one.play(0).board[0])
    }

    @Test fun tapsThatDontCountChangeNothing() {
        val one = two.play(4)
        assertSame("filled square", one, one.play(4))
        assertSame("no such square", one, one.play(9))
        assertSame("no such square", one, one.play(-1))
        val won = two.playAll(0, 3, 1, 4, 2)
        assertEquals(Mark.X, won.winner)
        assertSame("after the end", won, won.play(8))
        assertEquals("counted once", 1, won.xWins)
    }

    @Test fun thePhoneRepliesInTheSameMove() {
        for (mode in listOf(GameMode.Easy, GameMode.Hard)) {
            val game = TicTacToe(mode).play(4)
            assertEquals(1, game.board.count { it == Mark.X })
            assertEquals(1, game.board.count { it == Mark.O })
            assertEquals(Mark.X, game.turn)
        }
    }

    @Test fun easyCanPickAnyEmptySquare() {
        val replies = (0 until 8).map { n -> TicTacToe(GameMode.Easy).play(4, pick(n)).board.indexOf(Mark.O) }
        assertEquals(setOf(0, 1, 2, 3, 5, 6, 7, 8), replies.toSet())
    }

    @Test fun theStarterAlternatesAndTheScoreStays() {
        val won = two.playAll(0, 3, 1, 4, 2)
        val next = won.newGame()
        assertEquals(Mark.O, next.turn)
        assertTrue(next.board.all { it == null })
        assertEquals(1, next.xWins)
        assertEquals(Mark.X, next.play(0).newGame().turn)
    }

    @Test fun whenThePhoneStartsItsMoveIsAlreadyThere() {
        val game = TicTacToe(GameMode.Hard).play(0).newGame()
        assertEquals(Mark.O, game.starter)
        assertEquals(1, game.board.count { it == Mark.O })
        assertEquals(0, game.board.count { it == Mark.X })
        assertEquals(Mark.X, game.turn)
    }

    @Test fun newGameOnAnUntouchedBoardKeepsTheStarter() {
        assertSame(two, two.newGame())
        val phoneStarted = TicTacToe(GameMode.Easy).play(0).newGame()
        assertSame(phoneStarted, phoneStarted.newGame())
    }

    @Test fun anotherModeStartsAfreshAndTheSameModeKeepsTheGame() {
        val played = two.playAll(0, 3, 1, 4, 2)
        assertSame(played, played.with(GameMode.Two))
        assertEquals(TicTacToe(GameMode.Hard), played.with(GameMode.Hard))
    }

    @Test fun hardTakesAWinAndBlocksALoss() {
        assertEquals(listOf(2), TicTacToe.bestMoves(board("OO.XX...."), Mark.O))
        assertEquals(listOf(2), TicTacToe.bestMoves(board("XX..O...."), Mark.O))
    }

    /** Plays every sequence of your moves against every reply hard mode may choose, whoever starts. */
    @Test fun hardNeverLoses() {
        val seen = HashSet<List<Mark?>>()
        var ended = 0
        fun check(game: TicTacToe) {
            if (!seen.add(game.board + game.starter)) return
            assertTrue("hard lost: ${game.board}", game.winner != Mark.X)
            if (game.over) {
                ended++
                return
            }
            assertEquals("your turn", Mark.X, game.turn)
            for (square in 0 until 9) {
                if (game.board[square] != null) continue
                val mine = game.board.toMutableList().also { it[square] = Mark.X }
                val replies = if (game.copy(board = mine).over) 1 else TicTacToe.bestMoves(mine, Mark.O).size
                for (n in 0 until replies) check(game.play(square, pick(n)))
            }
        }
        check(TicTacToe(GameMode.Hard))
        val ready = TicTacToe(GameMode.Hard).play(0)
        for (n in 0 until 9) check(ready.newGame(pick(n)))
        assertTrue("games were played to the end", ended > 50)
    }

    @Test fun eachWidgetKeepsItsOwnGameThroughASave() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val st = AppState().withGame(7) { it.with(GameMode.Two).play(4) }.withGame(8) { it.with(GameMode.Hard) }
        val again = json.decodeFromString(AppState.serializer(), json.encodeToString(AppState.serializer(), st))
        assertEquals(st.games, again.games)
        assertEquals(Mark.X, again.gameFor(7).board[4])
        assertEquals(setOf(8), again.withoutWidgets(listOf(7)).games.keys)
        assertTrue("settings saved before the game existed still load", json.decodeFromString(AppState.serializer(), "{}").games.isEmpty())
    }

    // ---- 6×6, four in a row ----

    private fun six(mode: GameMode) = TicTacToe(mode).with(mode, Grid.Six)

    /** Six rows of six, with . for an empty square. */
    private fun rows(vararg rows: String) = board(rows.joinToString(""))

    @Test fun everyFourInARowWinsOnSixBySix() {
        assertEquals("18 across, 18 down, 9 on each diagonal", 54, Grid.Six.lines.toSet().size)
        for (mark in Mark.entries) for (line in Grid.Six.lines) {
            val game = six(GameMode.Two).copy(board = List(36) { if (it in line) mark else null })
            assertEquals(mark, game.winner)
            assertEquals(line.toSet(), game.winning)
        }
    }

    @Test fun threeInARowOrALineRoundTheEdgeDoesntWinOnSixBySix() {
        assertNull(six(GameMode.Two).copy(board = List(36) { if (it in 0..2) Mark.X else null }).winner)
        assertNull("4, 5 and the next row's 6, 7", six(GameMode.Two).copy(board = List(36) { if (it in 4..7) Mark.X else null }).winner)
    }

    @Test fun aFullSixBySixBoardWithNoLineIsADraw() {
        val full = rows("XXOOXX", "OOXXOO", "XXOOXX", "OOXXOO", "XXOOXX", "OOXXOO")
        val last = six(GameMode.Two).copy(board = full.toMutableList().also { it[35] = null }, starter = Mark.X)
        // 35 marks are down, so the starter's opponent, O, plays the last square.
        val game = last.play(35)
        assertTrue(game.over)
        assertNull(game.winner)
        assertEquals(1, game.draws)
    }

    @Test fun changingTheBoardStartsAfresh() {
        val played = two.playAll(0, 3, 1, 4, 2)
        val big = played.with(GameMode.Two, Grid.Six)
        assertEquals(36, big.board.size)
        assertEquals(0, big.xWins)
        assertSame(big, big.with(GameMode.Two, Grid.Six))
        assertEquals("a new game keeps the board", Grid.Six, big.play(0).newGame().grid)
        assertEquals(9, big.with(GameMode.Two, Grid.Three).board.size)
    }

    @Test fun theNewestMoveIsKept() {
        val game = six(GameMode.Hard).play(14)
        assertEquals(Mark.O, game.board[game.last!!])
        assertNull(game.newGame().last)
    }

    @Test fun youAlwaysStartAgainstHardOnSixBySix() {
        assertEquals(Mark.X, six(GameMode.Hard).play(14).newGame().starter)
        assertEquals(Mark.O, six(GameMode.Easy).play(14).newGame().starter)
    }

    @Test fun hardWinsAndBlocksOnSixBySix() {
        val win = rows("......", ".OOO.X", "..XXX.", "......", "......", "......")
        assertEquals("its own four comes first", setOf(6, 10), FourInARow.bestMoves(win, Mark.O).toSet())
        val block = rows("......", ".OXXX.", "......", "..O...", "......", "......")
        assertEquals(listOf(11), FourInARow.bestMoves(block, Mark.O))
        // Two in a row with both ends open turns into a three nobody can stop, so it has to act now.
        val open = rows("......", "......", "..XX..", "..O...", "......", "......")
        for (move in FourInARow.bestMoves(open, Mark.O)) assertTrue("$move is on the row", move in 12..17)
    }

    @Test fun easyOnSixBySixTakesAWinAndSometimesMissesABlock() {
        val win = rows("XOOO..", "XX....", "......", "......", "......", "......")
        for (seed in 1..20) assertEquals(listOf(4), FourInARow.easyMoves(win, Mark.O, Random(seed)))
        val threat = rows("OXXX..", "......", "..O...", "......", "......", "......")
        val blocked = (1..40).count { FourInARow.easyMoves(threat, Mark.O, Random(it)) == listOf(4) }
        assertTrue("blocked $blocked of 40", blocked in 8..32)
    }

    /** Hard, going second, against moves picked by easy. */
    @Test fun hardBeatsEasyOnSixBySix() {
        for (seed in 1..20) {
            val random = Random(seed)
            var game = six(GameMode.Hard)
            while (!game.over) game = game.play(FourInARow.easyMoves(game.board, Mark.X, random).random(random), random)
            assertEquals("game $seed", Mark.O, game.winner)
        }
    }

    @Test fun aSixBySixGameSurvivesASaveAndOldGamesStillLoad() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val game = six(GameMode.Easy).play(20)
        assertEquals(game, json.decodeFromString(TicTacToe.serializer(), json.encodeToString(TicTacToe.serializer(), game)))
        val old = json.decodeFromString(TicTacToe.serializer(), """{"mode":"Two","board":["X",null,null,null,null,null,null,null,null],"starter":"X","xWins":2}""")
        assertEquals(Grid.Three, old.grid)
        assertEquals(Mark.O, old.turn)
        assertEquals(2, old.xWins)
    }
}
