package com.mg4.arcade

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign

class TanksScreen(app: ArcadeView, private val g: Tanks, private val level: Level) : Screen(app) {
    private class Boom(val x: Float, val y: Float, val r: Float, val dirt: Boolean) { var age = 0f }

    private class Popup(val x: Float, val y: Float, val text: String, val color: Int) { var age = 0f }

    private val family = app.store.family
    private val people = arrayOf(family.at(0), if (level == Level.HUMAN) family.at(1) else carsTank())
    private val looks = people.map { it.look }
    private val booms = mutableListOf<Boom>()
    private val popups = mutableListOf<Popup>()
    /** The path of each player's latest shot. It stays on show to help them correct the next one. */
    private val flights = Array(2) { mutableMapOf<Shot, Flight>() }
    private var tray = false
    private val pixels = IntArray(PW * PH)
    private val sky = IntArray(PW * PH)
    private val scene = Bitmap.createBitmap(PW, PH, Bitmap.Config.ARGB_8888)
    private val chunky = Paint().apply { isFilterBitmap = false }
    private val whole = RectF(0f, 0f, W, Tanks.H.toFloat())
    private var skyKey = -1
    private var asked = false
    private var plan: Tanks.Plan? = null
    private var wait = 0f
    private var shownAngle = floatArrayOf(g.tanks[0].angle.toFloat(), g.tanks[1].angle.toFloat())
    private var pull: FloatArray? = null
    /** Seconds left on the "whose turn" banner. Two-player games only. */
    private var banner = if (level == Level.HUMAN) BANNER else 0f

    /** Bigger for harder levels, and never the same colour as the person it's playing. */
    private fun carsTank() = Profile(-1, "The car", if (family.at(0).colour == Colour.ORANGE) Colour.BLUE else Colour.ORANGE).apply {
        style = when (level) { Level.EASY -> Style.SCOUT; Level.MEDIUM -> Style.CLASSIC; else -> Style.HEAVY }
    }
    private fun color(p: Int) = looks[p].rgb

    private val carsTurn get() = level != Level.HUMAN && g.turn == 1 && g.phase == Tanks.Phase.AIM
    private val canAim get() = g.phase == Tanks.Phase.AIM && !carsTurn && !g.driving
    override val moving get() = carsTurn || g.driving || banner > 0 || popups.isNotEmpty() || booms.isNotEmpty() || g.phase == Tanks.Phase.FLIGHT || g.phase == Tanks.Phase.SETTLE

    init { g.events.clear(); paintScene() }

    override fun save() = app.store.put(Game.TANKS.key, level, g.wins, g.encode())
    private fun name(p: Int) = app.store.label(p, level)

    override fun update(dt: Float) {
        val before = g.phase
        if (banner > 0) banner -= dt
        val hp = g.tanks.map { it.hp }; val shield = g.tanks.map { it.shield }
        g.update(dt)
        if (g.phase == Tanks.Phase.FLIGHT || before == Tanks.Phase.FLIGHT) {
            for (s in g.shots) flights[g.turn].getOrPut(s) { Flight() }
            for ((s, f) in flights[g.turn]) f.add(s.x, s.y)
        }
        g.tanks.forEachIndexed { i, t ->
            if (t.shield < shield[i]) popups.add(Popup(t.x.toFloat(), t.y - 135, if (t.shield == 0) "Shield gone" else "Blocked", SHIELD))
            if (t.hp < hp[i]) popups.add(Popup(t.x.toFloat(), t.y - 90, "−${hp[i] - t.hp}", Color.WHITE))
        }
        popups.forEach { it.age += dt }; popups.removeAll { it.age > 1.3f }
        booms.forEach { it.age += dt }; booms.removeAll { it.age > 0.55f }
        handleEvents()
        if (g.phase != before) {
            if (g.phase == Tanks.Phase.ROUND_OVER || g.phase == Tanks.Phase.MATCH_OVER)
                app.sfx.play(if (g.roundWinner < 0) Sfx.Id.DRAW else if (g.roundWinner == 1 && level != Level.HUMAN) Sfx.Id.LOSE else Sfx.Id.WIN)
            if (g.phase == Tanks.Phase.MATCH_OVER) { family.record(g.roundWinner, level); app.store.saveFamily() }
            if (g.phase != Tanks.Phase.FLIGHT && g.phase != Tanks.Phase.SETTLE) save()
            if (g.phase == Tanks.Phase.AIM) newTurn()
        }
        if (carsTurn) carTurn(dt)
    }

    private fun newTurn() { if (level == Level.HUMAN) banner = BANNER }

    private fun handleEvents() {
        var redraw = false
        for (e in g.events) when (e) {
            is TankEvent.Fired -> { flights[g.turn].clear(); app.sfx.play(Sfx.Id.FIRE) }
            is TankEvent.Blast -> { booms.add(Boom(e.x, e.y, e.radius, e.dirt)); app.sfx.play(if (e.dirt) Sfx.Id.DIRT else if (e.radius > 60) Sfx.Id.BIG_BOOM else Sfx.Id.BOOM) }
            TankEvent.GroundChanged -> redraw = true
        }
        g.events.clear()
        if (redraw) paintScene()
    }

    /** The car thinks, swings its barrel round, then fires. */
    private fun carTurn(dt: Float) {
        if (!asked) { asked = true; plan = null; wait = 0f; val copy = g.copy(); app.think({ copy.plan(level) }) { plan = it } }
        val p = plan ?: return
        if (p.shield) g.raiseShield()
        g.select(p.weapon)
        val left = p.angle - shownAngle[1]
        shownAngle[1] += sign(left) * minOf(abs(left), 90 * dt)
        g.aim(shownAngle[1].roundToInt(), p.power)
        if (abs(left) < 0.5f) wait += dt
        if (wait > 0.5f) { g.aim(p.angle, p.power); g.fire(); handleEvents(); asked = false }
    }

    // ---- Aiming ----
    override fun down(x: Float, y: Float) { banner = 0f; if (tray) { tray = false; return }; if (canAim && y > 110 && y < BAR) pull = floatArrayOf(x, y, x, y) }

    override fun drag(x: Float, y: Float) {
        val p = pull ?: return
        if (!canAim) return
        p[2] = x; p[3] = y
        val dx = p[0] - x; val dy = p[1] - y // pulling back sends it the other way, like a slingshot
        val len = hypot(dx, dy)
        if (len < 15) return
        var a = (atan2(-dy, dx) * 180 / PI).roundToInt()
        if (a < 0) a = if (a < -90) 180 else 0
        g.aim(a, (len / 3.2f).roundToInt())
    }

    override fun up() { pull = null }

    // ---- Drawing ----
    override fun draw(ui: Ui) {
        ui.canvas.drawBitmap(scene, null, whole, chunky)
        g.tanks.forEachIndexed { i, t ->
            if (!(carsTurn && i == 1)) shownAngle[i] = t.angle.toFloat()
            if (t.shield > 0) { ui.circle(t.x.toFloat(), t.y - 24, 62f, C.fade(SHIELD, 50)); ui.ring(t.x.toFloat(), t.y - 24, 62f, C.fade(SHIELD, 90 + t.shield * 4), 5f) }
            if (t.hp > 0) drawTank(ui, t.x.toFloat(), t.y + 2, shownAngle[i], looks[i], 1.4f, lean(t))
            else { drawTank(ui, t.x.toFloat(), t.y + 2, 20f, Look(looks[i].style, Color.rgb(70, 70, 76)), 1.4f, lean(t)); for (n in 0..2) ui.circle(t.x + n * 7f - 6, t.y - 52 - n * 18, 9f + n * 4, Color.argb(130, 60, 60, 64)) }
        }
        if (canAim) {
            for (f in flights[g.turn].values) if (f.n > 0) {
                for (n in 0 until f.n step 3) ui.circle(f.xs[n], f.ys[n], 3f, C.fade(Color.WHITE, 95))
                val x = f.xs[f.n - 1]; val y = f.ys[f.n - 1]
                for (s in intArrayOf(-1, 1)) ui.line(x - 9, y - 9 * s, x + 9, y + 9 * s, C.fade(Color.WHITE, 170), 5f)
            }
            for ((x, y) in g.preview(if (people[g.turn].longAim) 22 else 9)) ui.circle(x, y, 4f, Color.WHITE)
            val t = g.current; val bob = t.y - 112
            ui.line(t.x - 12f, bob, t.x.toFloat(), bob + 12, C.GOLD, 6f); ui.line(t.x + 12f, bob, t.x.toFloat(), bob + 12, C.GOLD, 6f)
            pull?.let { ui.line(it[0], it[1], it[2], it[3], Color.argb(170, 255, 255, 255), 5f); ui.circle(it[2], it[3], 16f, Color.argb(170, 255, 255, 255)) }
        }
        if (g.phase == Tanks.Phase.FLIGHT || g.phase == Tanks.Phase.SETTLE) for (f in flights[g.turn].values) drawTrail(ui, f, people[g.turn].trail, color(g.turn))
        for (s in g.shots) {
            if (s.y < 100) { ui.line(s.x - 10, 122f, s.x, 108f, C.GOLD, 6f); ui.line(s.x + 10, 122f, s.x, 108f, C.GOLD, 6f) }
            ui.circle(s.x, s.y - if (s.rolling != 0) 8 else 0, if (s.weapon == Weapon.BIG || s.weapon == Weapon.ROLLER) 10f else 6f, Color.WHITE)
            ui.circle(s.x, s.y - if (s.rolling != 0) 8 else 0, if (s.weapon == Weapon.BIG || s.weapon == Weapon.ROLLER) 7f else 4f, Color.rgb(40, 40, 48))
        }
        for (b in booms) {
            val p = b.age / 0.55f; val r = b.r * (0.4f + 0.6f * minOf(1f, p * 3)); val alpha = (255 * (1 - p)).toInt()
            if (b.dirt) ui.circle(b.x, b.y, r, Color.argb(alpha / 2, 150, 110, 70))
            else { ui.circle(b.x, b.y, r, Color.argb(alpha, 230, 80, 30)); ui.circle(b.x, b.y, r * 0.7f, Color.argb(alpha, 255, 170, 50)); ui.circle(b.x, b.y, r * 0.35f, Color.argb(alpha, 255, 245, 200)) }
        }
        for (p in popups) {
            val y = maxOf(150f, p.y - p.age * 45); val alpha = ((1.3f - p.age) * 500).toInt()
            ui.text(p.text, p.x.coerceIn(120f, W - 120) + 3, y + 3, 48f, C.fade(Color.BLACK, alpha)); ui.text(p.text, p.x.coerceIn(120f, W - 120), y, 48f, C.fade(p.color, alpha))
        }
        drawTop(ui)
        if (g.phase == Tanks.Phase.ROUND_OVER || g.phase == Tanks.Phase.MATCH_OVER) drawResult(ui) else drawControls(ui)
        if (banner > 0 && g.phase == Tanks.Phase.AIM) {
            ui.rect(W / 2 - 400, 215f, W / 2 + 400, 365f, C.shade(color(g.turn), 0.5f), 26f)
            ui.text("${name(g.turn)}'s turn", W / 2, 290f, 80f, max = 740f)
        }
    }

    /** How far the ground under a tank tips it, in degrees clockwise. */
    private fun lean(t: Tank): Float {
        val l = maxOf(0, t.x - 24); val r = minOf(Tanks.W - 1, t.x + 24)
        return (atan2(g.ground[r] - g.ground[l], (r - l).toFloat()) * 180 / PI.toFloat()).coerceIn(-32f, 32f)
    }

    private fun drawTop(ui: Ui) {
        ui.rect(0f, 0f, W, 100f, Color.argb(215, 16, 20, 31))
        ui.button("back", 14f, 8f, 150f, 84f, "Back", size = 28f) { back() }
        for (p in 0..1) {
            val l = if (p == 0) W - 14 - HP else 190f // player 0 is the driver, on the right
            val t = g.tanks[p]
            ui.text(name(p), l, 28f, 28f, color(p), Paint.Align.LEFT, max = 340f)
            for (n in 0..1) ui.circle(l + HP - 48 + n * 34, 28f, 11f, if (g.wins[p] > n) C.GOLD else C.KEY)
            ui.rect(l, 52f, l + HP, 86f, C.KEY, 6f)
            if (t.hp > 0) ui.rect(l, 52f, l + HP * t.hp / 100f, 86f, color(p), 6f)
            ui.text("${t.hp}", l + HP / 2, 69f, 26f, if (t.hp > 55) C.ink(color(p)) else C.TEXT)
        }
        ui.text("Round ${g.round}", W / 2, 24f, 26f, C.DIM, heavy = false)
        val c = W / 2
        if (g.wind == 0) ui.text("No wind", c, 66f, 32f)
        else {
            val d = if (g.wind > 0) 1 else -1; val n = 24f + abs(g.wind) * 7
            ui.text("Wind ${abs(g.wind)}", c - d * 75, 66f, 32f)
            ui.line(c + d * 15, 66f, c + d * (15 + n), 66f, C.GOLD, 8f)
            for (s in intArrayOf(-1, 1)) ui.line(c + d * (15 + n), 66f, c + d * (n + 1), 66f + s * 13, C.GOLD, 8f)
        }
    }

    private fun drawControls(ui: Ui) {
        val shared = level == Level.HUMAN
        // Two players: the bar takes the player's colour, and FIRE swaps to their side of the car.
        val flip = shared && g.turn == 1
        val move = if (flip) 272f else 0f
        ui.rect(0f, BAR, W, 720f, if (shared) C.shade(color(g.turn), 0.4f) else C.BG)
        val t = g.current; val on = canAim
        fun dial(id: String, l: Float, label: String, value: String, less: () -> Unit, more: () -> Unit) {
            ui.button("$id-", l, BAR + 8, 88f, 96f, "−", size = 48f, enabled = on, repeats = true) { less() }
            ui.text(label, l + 145, BAR + 28, 24f, C.DIM, heavy = false); ui.text(value, l + 145, BAR + 68, 40f, max = 100f)
            ui.button("$id+", l + 202, BAR + 8, 88f, 96f, "+", size = 48f, enabled = on, repeats = true) { more() }
        }
        // Plus always tips the barrel left, minus right, so it matches what you see for both tanks.
        fun close(act: () -> Unit): () -> Unit = { tray = false; act() }
        dial("angle", 14f + move, "Angle", "${t.angle}°", { g.aim(t.angle - 1, t.power) }, { g.aim(t.angle + 1, t.power) })
        dial("power", 318f + move, "Power", "${t.power}", { g.aim(t.angle, t.power - 1) }, { g.aim(t.angle, t.power + 1) })
        // Driving, as in Pocket Tanks: a few short moves a round, and they don't use up the turn.
        ui.button("left", 628f + move, BAR + 8, 88f, 96f, "◀", size = 36f, enabled = on && g.canDrive(-1), action = close { g.drive(-1) })
        ui.text("Drive", 776f + move, BAR + 28, 24f, C.DIM, heavy = false); ui.text("${t.moves} left", 776f + move, BAR + 68, 32f, max = 110f)
        ui.button("right", 836f + move, BAR + 8, 88f, 96f, "▶", size = 36f, enabled = on && g.canDrive(1), action = close { g.drive(1) })
        ui.button("shield", 938f + move, BAR + 8, 190f, 96f, "Shield", size = 30f, sub = if (t.shield > 0) "On" else if (t.shields > 0) "1 left" else "Used",
            selected = t.shield > 0, enabled = on && t.shields > 0, action = close { g.raiseShield(); app.sfx.play(Sfx.Id.PLACE) })
        ui.button("weapon", 1142f + move, BAR + 8, 492f, 96f, t.weapon.label, size = 36f, sub = (if (t.weapon == Weapon.SHELL) "Unlimited" else "${t.ammo[t.weapon.ordinal]} left") + if (tray) "" else ", tap to change",
            selected = tray, enabled = on) { tray = !tray }
        if (tray && on) {
            ui.rect(180f, 262f, W - 180, 598f, Color.argb(240, 16, 20, 31), 26f)
            Weapon.values().forEachIndexed { i, w ->
                val left = t.ammo[i]
                ui.button(w.name, 200f + i % 4 * 383, 280f + i / 4 * 155, 371f, 145f, w.label, size = 36f, sub = w.hint + if (w == Weapon.SHELL) "" else ", $left left",
                    selected = t.weapon == w, enabled = left > 0) { g.select(w); tray = false }
            }
        }
        ui.button("fire", if (flip) 14f else W - 272, BAR + 8, 258f, 96f, if (carsTurn) "Car's turn" else "FIRE", C.STOP, 42f, enabled = on) { tray = false; g.fire(); handleEvents() }
    }

    private fun drawResult(ui: Ui) {
        val done = g.phase == Tanks.Phase.MATCH_OVER
        val w = g.roundWinner
        ui.rect(W / 2 - 420, 190f, W / 2 + 420, 560f, Color.argb(240, 29, 38, 56), 26f)
        ui.text(if (w < 0) "Both tanks out!" else "${name(w)} wins ${if (done) "the match!" else "round ${g.round}"}", W / 2, 265f, 60f, if (w < 0) C.TEXT else color(w), max = 780f)
        ui.text(if (w < 0) "Nobody scores. Play that round again." else "${name(1)} ${g.wins[1]}  –  ${g.wins[0]} ${name(0)}", W / 2, 345f, 38f, heavy = false)
        ui.button("next", W / 2 - 210, 405f, 420f, 125f, if (done) "Rematch" else "Next round", C.GO, 44f) { g.advance(); handleEvents(); asked = false; flights.forEach { it.clear() }; popups.clear(); newTurn(); save() }
    }

    /** Paints sky and ground at half size, so they show as chunky pixels. */
    private fun paintScene() {
        val t = g.theme
        if (skyKey != t) {
            skyKey = t
            for (y in 0 until PH) for (x in 0 until PW) {
                val band = ((y + (if ((x + y) % 2 == 0) 5 else 0)) / 11) * 11f / 300 // stepped, dithered bands
                sky[y * PW + x] = mix(SKY[t][0], SKY[t][1], band.coerceIn(0f, 1f))
            }
            if (t == 0) { val r = java.util.Random(4); repeat(130) { sky[(50 + r.nextInt(150)) * PW + r.nextInt(PW)] = Color.WHITE } }
            for (y in -32..32) for (x in -32..32) if (x * x + y * y <= 32 * 32) sky[(105 + y) * PW + PW / 2 + x] = SKY[t][2]
        }
        sky.copyInto(pixels)
        for (x in 0 until PW) {
            val top = (g.ground[x * 2] / 2).toInt()
            // Steep crater walls get grass too, down to the lower neighbour.
            val side = maxOf(g.ground[maxOf(0, x * 2 - 2)], g.ground[minOf(Tanks.W - 1, x * 2 + 2)]).toInt() / 2
            for (y in top until PH) {
                val deep = y - top
                val speck = ((x * 7349 + y * 9151) xor (x * y)) % 11 == 0
                pixels[y * PW + x] = when {
                    deep < 4 || y < side + 2 -> LAND[t][0]
                    speck -> C.shade(LAND[t][1], 0.8f)
                    deep / 26 % 2 == 0 -> LAND[t][1]
                    else -> C.shade(LAND[t][1], 0.9f)
                }
            }
        }
        scene.setPixels(pixels, 0, PW, 0, 0, PW, PH)
    }

    private fun mix(a: Int, b: Int, f: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt(),
    )

    private companion object {
        const val W = ArcadeView.W
        const val BAR = 608f
        /** Width of the health bars. */
        const val HP = 440f
        val SHIELD = Color.rgb(130, 225, 255)
        const val BANNER = 1.4f
        const val PW = Tanks.W / 2
        const val PH = Tanks.H / 2
        private fun c(s: String) = Color.parseColor(s)
        /** Night, desert, snow: sky top, sky bottom, moon or sun. */
        val SKY = arrayOf(intArrayOf(c("#0B1038"), c("#6A3A7C"), c("#F2EBD0")), intArrayOf(c("#3E7CC4"), c("#F3C48A"), c("#FFF0B0")), intArrayOf(c("#7FA9D6"), c("#DCEBF7"), c("#FFFFFF")))
        val LAND = arrayOf(intArrayOf(c("#5BD98A"), c("#6B4A33")), intArrayOf(c("#F0B45E"), c("#A85A32")), intArrayOf(c("#FFFFFF"), c("#66788F")))
    }
}
