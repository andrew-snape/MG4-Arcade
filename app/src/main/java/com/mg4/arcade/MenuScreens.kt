package com.mg4.arcade

private const val W = ArcadeView.W

enum class Game(val key: String, val title: String, val blurb: String) {
    TANKS("tanks", "Tanks", "Aim, fire, mind the wind"),
    FOUR("four", "Four in a Row", "Drop discs, line up four"),
    TTT("ttt", "Tic Tac Toe", "Classic or three-piece twist"),
}

class MenuScreen(app: ArcadeView) : Screen(app) {
    override fun back() = app.quit()

    override fun draw(ui: Ui) {
        ui.text("SnapeOS Arcade", 60f, 76f, 58f, align = android.graphics.Paint.Align.LEFT)
        ui.button("sound", W - 520, 26f, 260f, 96f, if (app.store.sound) "Sound on" else "Sound off", size = 30f) {
            app.store.sound = !app.store.sound; app.sfx.on = app.store.sound
        }
        ui.button("exit", W - 240, 26f, 180f, 96f, "Close", size = 30f) { app.quit() }
        Game.values().forEachIndexed { i, g ->
            val l = 60f + i * 610; val w = 580f
            ui.button(g.key, l, 160f, w, 500f, "", C.PANEL) { app.show(if (g == Game.TANKS) TanksSetupScreen(app) else SetupScreen(app, g)) }
            val cx = l + w / 2
            when (g) {
                Game.TANKS -> {
                    ui.rect(cx - 190, 400f, cx + 190, 420f, C.GO, 6f)
                    drawTank(ui, cx - 110, 400f, 40f, app.store.family.at(1).look, 1.9f); drawTank(ui, cx + 115, 400f, 145f, app.store.family.at(0).look, 1.9f)
                    for (n in 0..4) ui.circle(cx - 40 + n * 24, 285f - 18 * (2 - kotlin.math.abs(n - 2)), 6f, C.GOLD)
                }
                Game.FOUR -> for (r in 0..2) for (c in 0..3) {
                    val who = listOf(-1, -1, 1, 0, -1, 1, 0, 1, 1, 0, 0, 1)[r * 4 + c]
                    ui.circle(cx - 111 + c * 74, 250f + r * 74, 31f, if (who < 0) C.BG else C.PLAYER[who])
                }
                Game.TTT -> {
                    for (n in 0..1) { ui.line(cx - 35 + n * 70, 225f, cx - 35 + n * 70, 425f, C.DIM, 7f); ui.line(cx - 100, 290f + n * 70, cx + 100, 290f + n * 70, C.DIM, 7f) }
                    drawMark(ui, 0, cx, 325f, 22f, 10f); drawMark(ui, 1, cx + 70, 255f, 22f, 10f); drawMark(ui, 0, cx - 70, 395f, 22f, 10f)
                }
            }
            ui.text(g.title, cx, 490f, 50f, max = w - 40)
            ui.text("1 or 2 players", cx, 610f, 30f)
            val saved = app.store.get(g.key)
            ui.text(if (saved != null && canResume(g, saved.game)) "Game in progress" else g.blurb, cx, 550f, 30f, if (saved != null && canResume(g, saved.game)) C.GOLD else C.DIM, heavy = false, max = w - 40)
        }
    }
}

fun canResume(g: Game, s: String): Boolean = when (g) {
    Game.TANKS -> Tanks.decode(s)?.let { it.phase != Tanks.Phase.MATCH_OVER }
    Game.FOUR -> FourInARow.decode(s)?.let { !it.isOver && it.count > 0 }
    Game.TTT -> TicTacToe.decode(s)?.let { !it.isOver && it.moves.any { m -> m.isNotEmpty() } }
} ?: false

/** Choose an opponent, or carry on with the saved game. Tanks has its own: TanksSetupScreen. */
class SetupScreen(app: ArcadeView, private val game: Game) : Screen(app) {
    private val saved = app.store.get(game.key)?.takeIf { canResume(game, it.game) }
    private var twist = false
    private val top = if (saved == null && game != Game.TTT) 330f else 510f

    private fun start(level: Level) = app.show(
        when (game) {
            Game.FOUR -> FourScreen(app, FourInARow(), level, intArrayOf(0, 0))
            else -> TttScreen(app, TicTacToe(twist), level, intArrayOf(0, 0))
        },
    )

    private fun resume(s: Store.Saved) { s.reseat(app.store.family); app.show(
        when (game) {
            Game.FOUR -> FourScreen(app, FourInARow.decode(s.game)!!, s.level, s.score)
            else -> TttScreen(app, TicTacToe.decode(s.game)!!, s.level, s.score)
        },
    ) }

    override fun draw(ui: Ui) {
        ui.button("back", 40f, 26f, 180f, 96f, "Back") { back() }
        ui.text(game.title, W / 2, 76f, 58f)
        if (saved != null) ui.button("resume", W / 2 - 330, 150f, 660f, 120f, "Carry on", C.GO, 42f,
            sub = if (saved.level == Level.HUMAN) "${saved.name(1, app.store.family)} v ${saved.name(0, app.store.family)}" else "Against the car, ${saved.level.label.lowercase()}") { resume(saved) }
        if (game == Game.TTT) {
            ui.button("classic", W / 2 - 480, 300f, 460f, 110f, "Classic", size = 34f, sub = "The one you know", selected = !twist) { twist = false }
            ui.button("twist", W / 2 + 20, 300f, 460f, 110f, "Twist", size = 34f, sub = "3 pieces each, oldest vanishes", selected = twist) { twist = true }
        }
        if (saved != null && game != Game.TTT) ui.text("Or start a new game", W / 2, 360f, 32f, C.DIM, heavy = false)
        ui.text("1 player", 1250f, top - 40, 38f)
        ui.text("2 players", 340f, top - 40, 38f)
        ui.button("names", W - 340, 26f, 300f, 96f, "Players", size = 30f) { app.show(PlayersScreen(app, 0) { SetupScreen(app, game) }) }
        ui.button("p2", 60f, top, 560f, 150f, "${app.store.name(1)} v ${app.store.name(0)}", C.shade(C.PLAYER[0], 0.7f), 42f, sub = "Take turns on this screen") { start(Level.HUMAN) }
        listOf(Level.EASY, Level.MEDIUM, Level.HARD).forEachIndexed { i, l ->
            ui.button(l.name, 650f + i * 410, top, 390f, 150f, l.label, C.shade(C.PLAYER[1], 0.65f), 42f, sub = "Play the car") { start(l) }
        }
    }
}

fun drawMark(ui: Ui, player: Int, x: Float, y: Float, r: Float, width: Float, color: Int = C.PLAYER[player]) {
    if (player == 0) { ui.line(x - r, y - r, x + r, y + r, color, width); ui.line(x - r, y + r, x + r, y - r, color, width) }
    else ui.ring(x, y, r * 1.1f, color, width)
}

/** Shared by the two board games: turns, the car's moves, scores and the side panels. */
abstract class BoardScreen(app: ArcadeView, private val game: Game, val level: Level, val score: IntArray) : Screen(app) {
    protected abstract val turn: Int
    protected abstract val over: Boolean
    protected abstract val winner: Int
    protected abstract fun think(): Int
    protected abstract fun move(at: Int)
    protected abstract fun encode(): String
    protected abstract fun restart()
    private var asked = false
    private var answer = -1
    private var wait = 0f
    protected open val settling: Boolean get() = false
    private val carsTurn get() = level != Level.HUMAN && turn == 1 && !over
    override val moving get() = carsTurn || settling

    override fun update(dt: Float) {
        if (!carsTurn || settling) return
        if (!asked) { asked = true; wait = 0f; answer = -1; app.think({ think() }) { answer = it } }
        wait += dt
        if (answer >= 0 && wait > 0.6f) { asked = false; play(answer) }
    }

    protected fun tap(at: Int) { if (!carsTurn && !over && !settling) play(at) }

    private fun play(at: Int) {
        move(at)
        if (over) {
            if (winner >= 0) score[winner]++
            app.sfx.play(if (winner < 0) Sfx.Id.DRAW else if (winner == 1 && level != Level.HUMAN) Sfx.Id.LOSE else Sfx.Id.WIN)
        } else app.sfx.play(Sfx.Id.PLACE)
        save()
    }

    override fun save() = app.store.put(game.key, level, score, encode())
    private fun name(p: Int) = app.store.label(p, level)

    protected fun drawSides(ui: Ui, note: String? = null) {
        ui.button("back", 40f, 26f, 180f, 96f, "Back") { back() }
        for (p in 0..1) {
            val l = if (p == 0) W - 440 else 40f // player 0 is the driver, on the right
            val mine = !over && turn == p
            ui.rect(l, 230f, l + 400, 490f, C.PANEL, 18f)
            if (mine || (over && winner == p)) { ui.paint.style = android.graphics.Paint.Style.STROKE; ui.paint.strokeWidth = 7f; ui.paint.color = C.PLAYER[p]; ui.canvas.drawRoundRect(l, 230f, l + 400, 490f, 18f, 18f, ui.paint) }
            ui.text(name(p), l + 200, 285f, 44f, C.PLAYER[p], max = 360f)
            ui.text("${score[p]}", l + 200, 372f, 88f)
            val state = when {
                over && winner == p -> if (level != Level.HUMAN && p == 0) "You win!" else "Wins!"
                over && winner < 0 -> "Draw"
                mine && p == 1 && level != Level.HUMAN -> "Thinking…"
                mine -> "Your turn"
                else -> ""
            }
            ui.text(state, l + 200, 450f, 32f, if (over && winner == p) C.GOLD else C.TEXT, heavy = false)
        }
        if (note != null) ui.text(note, 240f, 550f, 26f, C.DIM, heavy = false, max = 400f)
        if (over && !settling) ui.button("again", W - 440, 540f, 400f, 130f, "Play again", C.GO, 42f) { restart(); asked = false; save() }
    }
}

class TttScreen(app: ArcadeView, private var g: TicTacToe, level: Level, score: IntArray) : BoardScreen(app, Game.TTT, level, score) {
    private var first = 0
    override val turn get() = g.turn
    override val over get() = g.isOver
    override val winner get() = g.winner
    override fun encode() = g.encode()
    override fun think(): Int = g.think(level)
    override fun move(at: Int) { g.play(at) }
    override fun restart() { first = 1 - first; g = TicTacToe(g.twist, first) }

    override fun draw(ui: Ui) {
        drawSides(ui, if (g.twist) "The faded piece goes next" else null)
        val s = 210f; val l = W / 2 - s * 1.5f; val t = 45f
        for (i in 0..8) {
            val x = l + i % 3 * s; val y = t + i / 3 * s
            ui.rect(x + 6, y + 6, x + s - 6, y + s - 6, C.PANEL, 16f)
            val o = g.owner(i)
            if (o >= 0) drawMark(ui, o, x + s / 2, y + s / 2, 56f, 22f, if (!g.isOver && g.leaving(g.turn) == i) C.shade(C.PLAYER[o], 0.42f) else C.PLAYER[o])
        }
        if (g.winner >= 0) g.line(g.winner)!!.let { w ->
            fun cx(i: Int) = l + (i % 3 + 0.5f) * s
            fun cy(i: Int) = t + (i / 3 + 0.5f) * s
            ui.line(cx(w[0]), cy(w[0]), cx(w[2]), cy(w[2]), C.GOLD, 14f)
        }
    }

    override fun down(x: Float, y: Float) {
        val c = ((x - (W / 2 - 315)) / 210).let { if (it < 0) -1 else it.toInt() }
        val r = ((y - 45) / 210).let { if (it < 0) -1 else it.toInt() }
        if (c in 0..2 && r in 0..2 && g.canPlay(r * 3 + c)) tap(r * 3 + c)
    }
}

class FourScreen(app: ArcadeView, private var g: FourInARow, level: Level, score: IntArray) : BoardScreen(app, Game.FOUR, level, score) {
    private var first = 0
    private var dropCol = -1; private var dropRow = 0; private var dropY = 0f; private var speed = 0f
    override val settling get() = dropCol >= 0
    override val turn get() = g.turn
    override val over get() = g.isOver
    override val winner get() = g.winner
    override fun encode() = g.encode()
    override fun think(): Int = g.think(level)
    override fun move(at: Int) { val r = g.play(at); if (r >= 0) { dropCol = at; dropRow = r; dropY = 40f; speed = 0f } }
    override fun restart() { first = 1 - first; g = FourInARow(first) }

    override fun update(dt: Float) {
        if (dropCol >= 0) { speed += 4200 * dt; dropY += speed * dt; if (dropY >= cy(dropRow)) dropCol = -1 }
        super.update(dt)
    }

    private fun cx(c: Int) = LEFT + (c + 0.5f) * S
    private fun cy(r: Int) = 690f - (r + 0.5f) * S

    override fun draw(ui: Ui) {
        drawSides(ui)
        ui.rect(LEFT - 14, 690 - 6 * S - 14, LEFT + 7 * S + 14, 704f, C.shade(C.KEY, 1.1f), 22f)
        for (c in 0 until 7) for (r in 0 until 6) {
            val o = if (c == dropCol && r == dropRow) -1 else g.at(c, r)
            ui.circle(cx(c), cy(r), 45f, C.BG)
            if (o >= 0) disc(ui, cx(c), cy(r), o)
            if (!settling && g.win?.contains(r * 7 + c) == true) ui.ring(cx(c), cy(r), 42f, C.GOLD, 9f)
        }
        if (dropCol >= 0) disc(ui, cx(dropCol), dropY, g.at(dropCol, dropRow))
    }

    private fun disc(ui: Ui, x: Float, y: Float, p: Int) { ui.circle(x, y, 44f, C.PLAYER[p]); ui.ring(x, y, 30f, C.shade(C.PLAYER[p], 0.75f), 5f) }

    /** Anywhere in a column counts, including above the board. */
    override fun down(x: Float, y: Float) {
        val c = ((x - LEFT) / S).let { if (it < 0) -1 else it.toInt() }
        if (g.canPlay(c)) tap(c)
    }

    private companion object { const val S = 104f; const val LEFT = W / 2 - 3.5f * S }
}
