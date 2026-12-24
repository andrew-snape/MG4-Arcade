package com.mg4.arcade

import kotlin.random.Random

/** Four in a Row rules and computer player. 7 columns, 6 rows, row 0 at the bottom. */
class FourInARow(first: Int = 0) {
    private val cells = IntArray(COLS * ROWS) { -1 }
    private val heights = IntArray(COLS)
    var turn = first; private set
    var count = 0; private set
    var win: List<Int>? = null; private set

    fun at(col: Int, row: Int) = cells[row * COLS + col]
    fun height(col: Int) = heights[col]
    val winner: Int get() = win?.let { cells[it[0]] } ?: -1
    val isDraw: Boolean get() = win == null && count == COLS * ROWS
    val isOver: Boolean get() = win != null || isDraw
    fun canPlay(col: Int) = col in 0 until COLS && heights[col] < ROWS && !isOver

    /** Drops a disc. Returns the row it lands in, or -1 if it can't go there. */
    fun play(col: Int): Int {
        if (!canPlay(col)) return -1
        val row = heights[col]
        put(col)
        if (lineAt(col, row)) win = WINS.first { w -> w.all { cells[it] == cells[row * COLS + col] } }.toList()
        return row
    }

    private fun put(col: Int) { cells[heights[col]++ * COLS + col] = turn; turn = 1 - turn; count++ }
    private fun undo(col: Int) { cells[--heights[col] * COLS + col] = -1; turn = 1 - turn; count-- }

    private fun lineAt(col: Int, row: Int): Boolean {
        val p = at(col, row)
        for ((dc, dr) in DIRS) {
            var n = 1
            for (s in intArrayOf(1, -1)) {
                var c = col + dc * s; var r = row + dr * s
                while (c in 0 until COLS && r in 0 until ROWS && at(c, r) == p) { n++; c += dc * s; r += dr * s }
            }
            if (n >= 4) return true
        }
        return false
    }

    fun copy(): FourInARow = FourInARow(turn).also {
        cells.copyInto(it.cells); heights.copyInto(it.heights); it.count = count; it.win = win
    }

    /** Picks a column for the player to move. Works on a copy, so it can run on another thread. */
    fun think(level: Level, rnd: Random = Random.Default): Int {
        val g = copy()
        val open = ORDER.filter { g.canPlay(it) }
        if (level == Level.EASY && rnd.nextInt(100) < 40) return open.random(rnd)
        val depth = when (level) { Level.EASY -> 2; Level.MEDIUM -> 4; else -> 8 }
        var best = Int.MIN_VALUE
        val picks = mutableListOf<Int>()
        for (c in open) {
            val v = g.scoreMove(c, depth - 1, -INF, INF)
            if (v > best) { best = v; picks.clear() }
            if (v == best) picks.add(c)
        }
        return picks.random(rnd)
    }

    private fun scoreMove(col: Int, depth: Int, alpha: Int, beta: Int): Int {
        val row = heights[col]
        put(col)
        val v = if (lineAt(col, row)) 100_000 + depth else -search(depth, -beta, -alpha)
        undo(col)
        return v
    }

    private fun search(depth: Int, alpha: Int, beta: Int): Int {
        if (count == COLS * ROWS) return 0
        if (depth <= 0) return evaluate()
        var a = alpha
        for (c in ORDER) {
            if (heights[c] >= ROWS) continue
            val v = scoreMove(c, depth - 1, a, beta)
            if (v > a) a = v
            if (a >= beta) break
        }
        return a
    }

    /** Counts lines still open to each side; longer ones are worth more. */
    private fun evaluate(): Int {
        var s = 0
        for (w in WINS) {
            var me = 0; var them = 0
            for (i in w) { val o = cells[i]; if (o == turn) me++ else if (o >= 0) them++ }
            if (them == 0) s += WEIGHT[me] else if (me == 0) s -= WEIGHT[them]
        }
        return s
    }

    fun encode() = "$turn;${cells.joinToString(",")}"

    companion object {
        const val COLS = 7
        const val ROWS = 6
        private const val INF = 1_000_000
        private val ORDER = intArrayOf(3, 2, 4, 1, 5, 0, 6)
        private val WEIGHT = intArrayOf(0, 1, 6, 30, 0)
        private val DIRS = listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)
        private val WINS: List<IntArray> = buildList {
            for (r in 0 until ROWS) for (c in 0 until COLS) for ((dc, dr) in DIRS)
                if (c + 3 * dc in 0 until COLS && r + 3 * dr in 0 until ROWS)
                    add(IntArray(4) { (r + it * dr) * COLS + c + it * dc })
        }

        fun decode(s: String): FourInARow? = runCatching {
            val (t, board) = s.split(';')
            val g = FourInARow(t.toInt())
            val saved = ints(board)
            require(g.turn in 0..1 && saved.size == COLS * ROWS && saved.all { it in -1..1 })
            for (c in 0 until COLS) {
                val column = (0 until ROWS).map { saved[it * COLS + c] }
                val h = column.indexOf(-1).let { if (it < 0) ROWS else it }
                require(column.drop(h).all { it == -1 })
                g.heights[c] = h
            }
            saved.forEachIndexed { i, v -> g.cells[i] = v }
            g.count = saved.count { it >= 0 }
            g.win = WINS.firstOrNull { w -> g.cells[w[0]] >= 0 && w.all { g.cells[it] == g.cells[w[0]] } }?.toList()
            g
        }.getOrNull()
    }
}
