package com.mg4.arcade

import kotlin.random.Random

/**
 * Tic Tac Toe rules and computer player. Players are 0 and 1.
 * Twist: each player keeps three pieces; placing a fourth removes their oldest.
 */
class TicTacToe(val twist: Boolean, first: Int = 0) {
    /** Cells held by each player, oldest first. */
    val moves = arrayOf(mutableListOf<Int>(), mutableListOf<Int>())
    var turn = first; private set

    fun owner(cell: Int): Int = when (cell) { in moves[0] -> 0; in moves[1] -> 1; else -> -1 }
    fun line(player: Int): IntArray? = LINES.firstOrNull { l -> l.all { it in moves[player] } }
    val winner: Int get() = if (line(0) != null) 0 else if (line(1) != null) 1 else -1
    val isDraw: Boolean get() = !twist && winner < 0 && moves[0].size + moves[1].size == 9
    val isOver: Boolean get() = winner >= 0 || isDraw

    /** The piece that goes when [player] next places one, or -1. */
    fun leaving(player: Int): Int = if (twist && moves[player].size == 3) moves[player][0] else -1

    fun canPlay(cell: Int) = cell in 0..8 && owner(cell) < 0 && !isOver

    fun play(cell: Int): Boolean {
        if (!canPlay(cell)) return false
        push(cell)
        return true
    }

    private fun push(cell: Int): Int {
        val mine = moves[turn]
        val gone = if (twist && mine.size == 3) mine.removeAt(0) else -1
        mine.add(cell)
        turn = 1 - turn
        return gone
    }

    private fun pop(gone: Int) {
        turn = 1 - turn
        val mine = moves[turn]
        mine.removeAt(mine.size - 1)
        if (gone >= 0) mine.add(0, gone)
    }

    fun copy(): TicTacToe = TicTacToe(twist, turn).also { for (p in 0..1) it.moves[p].addAll(moves[p]) }

    /** Picks a cell for the player to move. Works on a copy, so it can run on another thread. */
    fun think(level: Level, rnd: Random = Random.Default): Int {
        val g = copy()
        val open = (0..8).filter { g.owner(it) < 0 }
        if (level == Level.EASY && rnd.nextInt(100) < 65) return open.random(rnd)
        val depth = when (level) { Level.EASY -> 1; Level.MEDIUM -> 2; else -> if (twist) 8 else 9 }
        var best = Int.MIN_VALUE
        val picks = mutableListOf<Int>()
        for (c in open) {
            val gone = g.push(c)
            val v = -g.search(depth - 1, -INF, INF)
            g.pop(gone)
            if (v > best) { best = v; picks.clear() }
            if (v == best) picks.add(c)
        }
        return picks.random(rnd)
    }

    private fun search(depth: Int, alpha: Int, beta: Int): Int {
        // Only the player who just moved can have a line. More depth left = a quicker win.
        if (line(1 - turn) != null) return -(100 + depth)
        if (depth <= 0 || (!twist && moves[0].size + moves[1].size == 9)) return 0
        var a = alpha
        for (c in 0..8) {
            if (owner(c) >= 0) continue
            val gone = push(c)
            val v = -search(depth - 1, -beta, -a)
            pop(gone)
            if (v > a) a = v
            if (a >= beta) break
        }
        return a
    }

    fun encode() = "${if (twist) 1 else 0};$turn;${moves[0].joinToString(",")};${moves[1].joinToString(",")}"

    companion object {
        private const val INF = 10_000
        val LINES = listOf(
            intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8), intArrayOf(0, 3, 6),
            intArrayOf(1, 4, 7), intArrayOf(2, 5, 8), intArrayOf(0, 4, 8), intArrayOf(2, 4, 6),
        )

        fun decode(s: String): TicTacToe? = runCatching {
            val p = s.split(';')
            val g = TicTacToe(p[0] == "1", p[1].toInt())
            require(g.turn in 0..1)
            for (i in 0..1) g.moves[i].addAll(ints(p[2 + i]))
            val all = g.moves[0] + g.moves[1]
            require(all.all { it in 0..8 } && all.toSet().size == all.size)
            require(!g.twist || g.moves.all { it.size <= 3 })
            g
        }.getOrNull()
    }
}
