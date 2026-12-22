package com.thangkieu.purrlook.core

import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class Mark {
    X, O;

    val other: Mark get() = if (this == X) O else X
}

/** Who you play against on a tic-tac-toe widget. */
@Serializable
enum class GameMode(val label: String) {
    Easy("Phone (easy)"),
    Hard("Phone (hard)"),
    Two("2 players");

    /** The phone plays O; you are always X. */
    val phone: Boolean get() = this != Two
}

/**
 * One widget's tic-tac-toe game and its running score. Squares count from 0 at the top left, row by row.
 * It never changes in place: each move gives back a new game, and a move that isn't allowed gives back the same one.
 */
@Serializable
data class TicTacToe(
    val mode: GameMode = GameMode.Easy,
    val board: List<Mark?> = List(9) { null },
    /** Who made, or makes, the first move of this game. */
    val starter: Mark = Mark.X,
    val xWins: Int = 0,
    val oWins: Int = 0,
    val draws: Int = 0,
) {
    /** The three winning squares, or empty while nobody has won. A last move can win on two lines at once. */
    val winning: Set<Int>
        get() = LINES.filter { (a, b, c) -> board[a] != null && board[a] == board[b] && board[a] == board[c] }.flatten().toSet()

    val winner: Mark? get() = winning.firstOrNull()?.let { board[it] }
    val over: Boolean get() = winner != null || board.all { it != null }

    /** Whose move it is, or null once the game is over. */
    val turn: Mark?
        get() = when {
            over -> null
            board.count { it != null } % 2 == 0 -> starter
            else -> starter.other
        }

    /** True once a person has played in this game; the phone's opening move doesn't count. */
    private val begun: Boolean get() = board.any { it != null && (it == Mark.X || !mode.phone) }

    /** Your tap on [square], with the phone's reply already made. Filled squares and finished games ignore it. */
    fun play(square: Int, random: Random = Random): TicTacToe {
        if (over || square !in board.indices || board[square] != null) return this
        return place(square).reply(random)
    }

    /**
     * Clears the board and keeps the score; the other side starts. A board nobody has played on yet
     * is already a new game, so a double tap doesn't hand the start back.
     */
    fun newGame(random: Random = Random): TicTacToe =
        if (!begun) this else copy(board = EMPTY, starter = starter.other).reply(random)

    /** The same game if [to] is the mode it already has; otherwise a new game with the score at zero. */
    fun withMode(to: GameMode): TicTacToe = if (to == mode) this else TicTacToe(mode = to)

    private fun reply(random: Random): TicTacToe {
        if (!mode.phone || turn != Mark.O) return this
        val choices = if (mode == GameMode.Hard) bestMoves(board, Mark.O) else board.indices.filter { board[it] == null }
        return place(choices.random(random))
    }

    /** Puts the mark of whoever's turn it is on [square], and counts the game if that ends it. */
    private fun place(square: Int): TicTacToe {
        val next = copy(board = board.toMutableList().also { it[square] = turn })
        return when {
            !next.over -> next
            next.winner == Mark.X -> next.copy(xWins = xWins + 1)
            next.winner == Mark.O -> next.copy(oWins = oWins + 1)
            else -> next.copy(draws = draws + 1)
        }
    }

    companion object {
        private val EMPTY = List<Mark?>(9) { null }

        val LINES = listOf(
            listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
            listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
            listOf(0, 4, 8), listOf(2, 4, 6),
        )

        private const val FULL = 0b111_111_111
        private val LINE_BITS = LINES.map { line -> line.fold(0) { bits, i -> bits or (1 shl i) } }.toIntArray()

        /** Every move that is as good as any other for [me], found with minimax: win soonest, else draw, else lose latest. */
        fun bestMoves(board: List<Mark?>, me: Mark): List<Int> {
            fun bits(mark: Mark) = board.foldIndexed(0) { i, bits, m -> if (m == mark) bits or (1 shl i) else bits }
            val mine = bits(me)
            val theirs = bits(me.other)
            val scores = board.indices.filter { board[it] == null }.associateWith { -value(theirs, mine or (1 shl it)) }
            val best = scores.values.maxOrNull()
            return scores.filterValues { it == best }.keys.toList()
        }

        /** How good a position is for the side about to move, whose squares are [mine]. More empty squares, bigger win. */
        private fun value(mine: Int, theirs: Int): Int {
            val empty = FULL and (mine or theirs).inv()
            if (LINE_BITS.any { theirs and it == it }) return -(1 + Integer.bitCount(empty))
            if (empty == 0) return 0
            var best = Int.MIN_VALUE
            for (i in 0 until 9) {
                val bit = 1 shl i
                if (empty and bit != 0) best = maxOf(best, -value(theirs, mine or bit))
            }
            return best
        }
    }
}
