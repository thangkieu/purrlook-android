package com.thangkieu.purrlook.core

import kotlin.math.abs
import kotlin.random.Random

/**
 * The phone's side of the 6×6 game. That board has far too many positions to play out like 3×3, so it looks
 * some moves ahead and judges the board from there. It stops after a set number of positions instead of a set
 * time, so it picks the same moves on every phone.
 */
internal object FourInARow {
    private val LINES = Grid.Six.lines.map { it.toIntArray() }.toTypedArray()
    private val CELLS = Grid.Six.cells
    private val THROUGH = Array(CELLS) { c -> LINES.indices.filter { c in LINES[it] }.toIntArray() }
    private val NEAR = Array(CELLS) { c ->
        (0 until CELLS).filter { it != c && abs(it / 6 - c / 6) <= 1 && abs(it % 6 - c % 6) <= 1 }.toIntArray()
    }
    private val CENTRE = listOf(14, 15, 20, 21)

    /** What a line is worth with 0 to 4 marks of one side and none of the other. */
    private val WORTH = intArrayOf(0, 1, 8, 50, 0)
    private const val WIN = 100_000
    private const val POSITIONS = 8_000

    /** Easy: takes a win, sees only half of your threes, and otherwise plays anywhere beside a mark. */
    fun easyMoves(board: List<Mark?>, me: Mark, random: Random): List<Int> {
        val win = finishing(board, me)
        if (win.isNotEmpty()) return win
        val block = finishing(board, me.other)
        if (block.isNotEmpty() && random.nextBoolean()) return block
        val empty = board.indices.filter { board[it] == null }
        return empty.filter { c -> NEAR[c].any { board[it] != null } }.ifEmpty { empty }
    }

    /** Hard: the moves it finds equally good. It wins or blocks at once when it can. */
    fun bestMoves(board: List<Mark?>, me: Mark, positions: Int = POSITIONS): List<Int> {
        if (board.all { it == null }) return CENTRE
        finishing(board, me).ifEmpty { finishing(board, me.other) }.let { if (it.isNotEmpty()) return it }
        return Search(board, me, positions).best()
    }

    /** The empty squares that would give [mark] four in a row now. */
    private fun finishing(board: List<Mark?>, mark: Mark): List<Int> = LINES
        .filter { line -> line.count { board[it] == mark } == 3 }
        .mapNotNull { line -> line.firstOrNull { board[it] == null } }
        .distinct()

    /** Looks ahead with alpha-beta, one move deeper each time. Side 0 is the phone and side 1 is you. */
    private class Search(board: List<Mark?>, me: Mark, private val positions: Int) {
        private val cell = IntArray(CELLS) { if (board[it] == null) -1 else if (board[it] == me) 0 else 1 }
        /** How many marks each side has on each line. */
        private val count = Array(2) { side -> IntArray(LINES.size) { l -> LINES[l].count { cell[it] == side } } }
        private var left = cell.count { it < 0 }
        private var score = LINES.indices.sumOf(::worth)
        private var seen = 0

        fun best(): List<Int> {
            var order = moves(0)
            var best = order.take(1)
            for (depth in 1..left) {
                val values = ArrayList<Pair<Int, Int>>()
                var top = -2 * WIN
                for (move in order) {
                    put(move, 0)
                    // One below the best so far, so that an equally good move gets its exact value.
                    val value = -value(1, depth - 1, -2 * WIN, 1 - top, 1)
                    take(move, 0)
                    if (seen > positions) return best
                    values += move to value
                    top = maxOf(top, value)
                }
                best = values.filter { it.second == top }.map { it.first }
                order = values.sortedByDescending { it.second }.map { it.first }
                if (abs(top) > WIN / 2) break
            }
            return best
        }

        /** How good the position is for [side], who moves next. A sooner win is worth more. */
        private fun value(side: Int, depth: Int, low: Int, high: Int, ply: Int): Int {
            seen++
            if (finish(side) >= 0) return WIN - ply - 1
            if (left == 0) return 0
            val threat = finish(1 - side)
            if (threat >= 0 && finish(1 - side, except = threat) >= 0) return -(WIN - ply - 2)
            if (threat < 0 && (depth <= 0 || seen > positions)) return if (side == 0) score else -score
            // A move you have to make doesn't use up depth.
            val next = if (threat >= 0) listOf(threat) else moves(side)
            var best = -2 * WIN
            for (move in next) {
                put(move, side)
                val value = -value(1 - side, if (threat >= 0) depth else depth - 1, -high, -maxOf(low, best), ply + 1)
                take(move, side)
                best = maxOf(best, value)
                if (best >= high) break
            }
            return best
        }

        private fun worth(line: Int): Int = when {
            count[1][line] == 0 -> WORTH[count[0][line]]
            count[0][line] == 0 -> -WORTH[count[1][line]]
            else -> 0
        }

        private fun put(square: Int, side: Int) = set(square, side, 1)
        private fun take(square: Int, side: Int) = set(square, side, -1)

        private fun set(square: Int, side: Int, by: Int) {
            for (line in THROUGH[square]) {
                score -= worth(line)
                count[side][line] += by
                score += worth(line)
            }
            cell[square] = if (by > 0) side else -1
            left -= by
        }

        /** An empty square that gives [side] four in a row, other than [except], or -1. */
        private fun finish(side: Int, except: Int = -1): Int {
            for (l in LINES.indices) {
                if (count[side][l] != 3 || count[1 - side][l] != 0) continue
                for (c in LINES[l]) if (cell[c] < 0 && c != except) return c
            }
            return -1
        }

        /** The empty squares beside a mark, most promising first. */
        private fun moves(side: Int): List<Int> {
            val open = (0 until CELLS).filter { cell[it] < 0 }
            val gain = IntArray(CELLS)
            for (c in open) for (line in THROUGH[c]) {
                val mine = count[side][line]
                val theirs = count[1 - side][line]
                if (theirs == 0) gain[c] += WORTH[mine + 1] - WORTH[mine] + 1
                if (mine == 0) gain[c] += 2 * WORTH[theirs]
            }
            return open.filter { c -> NEAR[c].any { cell[it] >= 0 } }.sortedByDescending { gain[it] }
        }
    }
}
