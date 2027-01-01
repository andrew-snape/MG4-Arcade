package com.mg4.arcade

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** New weapons go on the end: saved matches store the position in this list. */
enum class Weapon(val label: String, val radius: Float, val damage: Int, val ammo: Int, val hint: String) {
    SHELL("Shell", 40f, 34, 99, "The standard shot"),
    BIG("Big bomb", 85f, 55, 2, "Huge blast"),
    TRIPLE("Triple", 30f, 20, 3, "Three small shells"),
    ROLLER("Roller", 48f, 40, 2, "Rolls downhill"),
    DIRT("Dirt bomb", 70f, 0, 2, "Builds a hill"),
    BOUNCER("Bouncer", 45f, 38, 2, "Bounces three times"),
    SPLITTER("Splitter", 26f, 16, 2, "Bursts into five"),
    HOMING("Homing", 36f, 30, 1, "Steers on the way down"),
}

class Tank(var x: Int) {
    var y = 0f
    var hp = 100
    var angle = 45
    var power = 60
    var weapon = Weapon.SHELL
    var ammo = Weapon.values().map { it.ammo }.toIntArray()
    /** Short drives left this round. */
    var moves = MOVES
    /** Shields left to raise this round, and what the raised one can still soak up. */
    var shields = 1
    var shield = 0

    companion object { const val MOVES = 4; const val SHIELD = 40 }
}

class Shot(var x: Float, var y: Float, var vx: Float, var vy: Float, val weapon: Weapon) {
    var rolling = 0
    var rollTime = 0f
    var bounces = 0
    var split = false
}

/** Something for the screen to show and play a sound for. */
sealed class TankEvent {
    class Fired(val x: Float, val y: Float) : TankEvent()
    class Blast(val x: Float, val y: Float, val radius: Float, val dirt: Boolean) : TankEvent()
    object GroundChanged : TankEvent()
}

/**
 * Turn-based artillery. No Android code, so the rules can be tested on the Mac.
 * The world is W x H, y pointing down; ground[x] is the height of the surface at x.
 * Angles: 0 points right, 90 straight up, 180 left.
 * Player 0 is on the right: the driver's side in a right-hand-drive car.
 */
class Tanks(private val rnd: Random = Random.Default) {
    enum class Phase { AIM, FLIGHT, SETTLE, ROUND_OVER, MATCH_OVER }

    val ground = FloatArray(W)
    val tanks = arrayOf(Tank(W - 200), Tank(200))
    val wins = intArrayOf(0, 0)
    val shots = mutableListOf<Shot>()
    val events = mutableListOf<TankEvent>()
    var phase = Phase.AIM; private set
    var turn = 0; private set
    var wind = 0; private set
    var round = 1; private set
    var theme = 0; private set
    /** Winner of the round just finished, or -1 for a draw. */
    var roundWinner = -1; private set
    var shotsThisRound = 0; private set
    private var starter = 0
    private var settle = 0f
    private var spare = 0f
    private var lastStable = ""
    private var drive = 0
    private val born = mutableListOf<Shot>()

    val driving: Boolean get() = drive != 0

    val current: Tank get() = tanks[turn]

    init { newRound() }

    private fun newRound() {
        val waves = List(4) { i -> Triple(rnd.nextDouble() * 2 * PI, (0.7 + rnd.nextDouble() * 0.6) * (i + 1), 105.0 / (i + 1)) }
        val base = 420.0 + rnd.nextInt(-30, 30)
        for (x in 0 until W) {
            var h = base
            for ((phase, freq, amp) in waves) h += amp * sin(phase + freq * x * 2 * PI / W)
            ground[x] = h.toFloat().coerceIn(TOP, FLOOR - 30)
        }
        tanks[0] = Tank(rnd.nextInt(W - 420, W - 130)).apply { angle = 135 }
        tanks[1] = Tank(rnd.nextInt(130, 420))
        for (t in tanks) {
            val h = ground[t.x]
            for (x in t.x - 60..t.x + 60) {
                val blend = ((abs(x - t.x) - 36) / 24f).coerceIn(0f, 1f)
                ground[x] = h + (ground[x] - h) * blend
            }
            t.y = h
        }
        theme = (round - 1 + rnd.nextInt(3)) % 3
        turn = starter
        shotsThisRound = 0
        events.add(TankEvent.GroundChanged)
        startTurn()
    }

    private fun startTurn() {
        wind = rnd.nextInt(-10, 11)
        phase = Phase.AIM
        drive = 0
        lastStable = build()
    }

    /** Next round after ROUND_OVER, or a fresh match after MATCH_OVER. */
    fun advance() {
        if (phase == Phase.ROUND_OVER) { if (roundWinner >= 0) round++ }
        else if (phase == Phase.MATCH_OVER) { wins.fill(0); round = 1 }
        else return
        starter = 1 - starter
        newRound()
    }

    fun select(w: Weapon) { if (phase == Phase.AIM && current.ammo[w.ordinal] > 0) current.weapon = w }
    fun aim(angle: Int, power: Int) {
        if (phase != Phase.AIM) return
        current.angle = angle.coerceIn(0, 180)
        current.power = power.coerceIn(MIN_POWER, 100)
    }

    /** True if the tank can drive that way: -1 left, 1 right. */
    fun canDrive(way: Int) = phase == Phase.AIM && !driving && current.moves > 0 && clear(current, way)

    /** A short drive. It doesn't use up the turn, but there are only a few each round. */
    fun drive(way: Int) {
        if (!canDrive(way)) return
        current.moves--
        drive = way * DRIVE
        spare = 0f
    }

    /** Blocked by the edge of the map, the other tank, or a slope too steep to climb. */
    private fun clear(t: Tank, way: Int): Boolean {
        val x = t.x + way
        val foe = tanks.first { it !== t }
        if (x !in EDGE until W - EDGE || (abs(x - foe.x) < GAP && abs(x - foe.x) < abs(t.x - foe.x))) return false
        return ground[t.x + way * 3] > t.y - 12f
    }

    /** Raising it doesn't use up the turn. It lasts until it has soaked up its share of damage. */
    fun raiseShield() {
        if (phase != Phase.AIM || current.shields == 0) return
        current.shields--
        current.shield = Tank.SHIELD
    }

    fun fire() {
        if (phase != Phase.AIM || driving) return
        val t = current
        val w = t.weapon
        if (w != Weapon.SHELL) t.ammo[w.ordinal]--
        val spread = if (w == Weapon.TRIPLE) floatArrayOf(-4f, 0f, 4f) else floatArrayOf(0f)
        for (d in spread) shots.add(launch(t, t.angle + d, t.power.toFloat(), w))
        if (t.ammo[w.ordinal] == 0) t.weapon = Weapon.SHELL
        shotsThisRound++
        spare = 0f
        phase = Phase.FLIGHT
        events.add(TankEvent.Fired(shots[0].x, shots[0].y))
    }

    private fun launch(t: Tank, angle: Float, power: Float, w: Weapon): Shot {
        val a = angle * PI.toFloat() / 180
        val v = power * SPEED
        return Shot(t.x + cos(a) * BARREL, t.y - PIVOT - sin(a) * BARREL, cos(a) * v, -sin(a) * v, w)
    }

    /** Runs the world forward. Safe to stop calling at any time: that is how a pause works. */
    fun update(dt: Float) {
        spare += min(dt, 0.1f)
        while (spare >= STEP) { spare -= STEP; tick() }
    }

    private fun tick() {
        when (phase) {
            Phase.AIM -> if (driving) {
                val t = current; val way = drive.sign
                if (clear(t, way)) { t.x += way; t.y = ground[t.x]; drive -= way } else drive = 0
            }
            Phase.FLIGHT -> {
                val it = shots.iterator()
                val blasts = mutableListOf<Shot>()
                while (it.hasNext()) {
                    val s = it.next()
                    when (advanceShot(s)) { HIT -> { blasts.add(s); it.remove() }; LOST -> it.remove() }
                }
                shots.addAll(born); born.clear()
                blasts.forEach { explode(it.x, it.y, it.weapon) }
                if (shots.isEmpty()) { phase = Phase.SETTLE; settle = 0f }
            }
            Phase.SETTLE -> {
                settle += STEP
                if (dropTanks() && settle > 0.7f) endTurn()
            }
            else -> Unit
        }
    }

    private fun advanceShot(s: Shot): Int {
        if (s.rolling != 0) return roll(s)
        s.vx += wind * WIND * STEP
        s.vy += GRAVITY * STEP
        if (s.vy > 0) {
            if (s.weapon == Weapon.HOMING) s.vx += ((tanks[1 - turn].x - s.x) * 5f).coerceIn(-650f, 650f) * STEP
            if (s.weapon == Weapon.SPLITTER && !s.split) {
                s.split = true
                for (d in intArrayOf(-2, -1, 1, 2)) born.add(Shot(s.x, s.y, s.vx + d * 45f, s.vy, s.weapon).apply { split = true })
            }
        }
        s.x += s.vx * STEP
        s.y += s.vy * STEP
        if (s.x < -300 || s.x > W + 300 || s.y > H + 50) return LOST
        if (tanks.any { touches(it, s.x, s.y) }) return HIT
        val c = s.x.toInt()
        if (c in 0 until W && s.y >= ground[c]) {
            s.y = ground[c]
            if (s.weapon == Weapon.BOUNCER && s.bounces < 3) { bounce(s, c); return FLYING }
            if (s.weapon != Weapon.ROLLER) return HIT
            val left = ground[max(0, c - 8)]; val right = ground[min(W - 1, c + 8)]
            s.rolling = if (abs(left - right) < 1f) (if (s.vx < 0) -1 else 1) else if (right > left) 1 else -1
        }
        return FLYING
    }

    private fun bounce(s: Shot, c: Int) {
        s.bounces++
        // The way straight out of the ground here; y points down, so up is negative.
        val slope = (ground[min(W - 1, c + 8)] - ground[max(0, c - 8)]) / 16f
        val size = hypot(slope, 1f)
        val nx = slope / size; val ny = -1f / size
        val into = s.vx * nx + s.vy * ny
        if (into < 0) { s.vx -= 1.65f * into * nx; s.vy -= 1.65f * into * ny }
        s.y -= 1f
    }

    private fun roll(s: Shot): Int {
        s.rollTime += STEP
        s.x += s.rolling * 260f * STEP
        val c = s.x.toInt()
        if (c !in 0 until W) return LOST
        s.y = ground[c]
        if (tanks.any { abs(it.x - s.x) < 32 && abs(it.y - s.y) < 40 }) return HIT
        val ahead = (c + s.rolling * 10).coerceIn(0, W - 1)
        // Stops where the ground turns uphill, or after four seconds.
        return if (ground[ahead] < s.y - 3f || s.rollTime > 4f) HIT else FLYING
    }

    private fun touches(t: Tank, x: Float, y: Float) = hypot(x - t.x, y - (t.y - BODY)) < REACH

    private fun explode(x: Float, y: Float, w: Weapon) {
        val r = w.radius
        val dirt = w == Weapon.DIRT
        for (c in max(0, (x - r).toInt())..min(W - 1, (x + r).toInt())) {
            val d = r * r - (c - x) * (c - x)
            if (d <= 0) continue
            val half = sqrt(d)
            if (dirt) ground[c] = max(TOP, ground[c] - half)
            else ground[c] = min(FLOOR, ground[c] + max(0f, y + half - max(y - half, ground[c])))
        }
        for (t in tanks) {
            if (w.damage > 0) {
                val gap = max(0f, hypot(x - t.x, y - (t.y - BODY)) - REACH)
                if (gap < r) hurt(t, (w.damage * (1 - gap / r)).toInt())
            }
            if (t.y > ground[t.x]) t.y = ground[t.x] // new dirt lifts the tank
        }
        events.add(TankEvent.Blast(x, y, r, dirt))
        events.add(TankEvent.GroundChanged)
    }

    private fun hurt(t: Tank, damage: Int) {
        val soaked = min(t.shield, damage)
        t.shield -= soaked
        t.hp = max(0, t.hp - (damage - soaked))
    }

    /** Lets tanks fall into new craters. True once both are resting. */
    private fun dropTanks(): Boolean {
        for (t in tanks) t.y = min(ground[t.x], t.y + 320 * STEP)
        return tanks.all { it.y >= ground[it.x] }
    }

    private fun endTurn() {
        val alive = tanks.map { it.hp > 0 }
        if (alive[0] && alive[1]) { turn = 1 - turn; startTurn(); return }
        roundWinner = if (alive[0]) 0 else if (alive[1]) 1 else -1
        if (roundWinner >= 0) wins[roundWinner]++
        phase = if (roundWinner >= 0 && wins[roundWinner] == 2) Phase.MATCH_OVER else Phase.ROUND_OVER
        lastStable = build()
    }

    /** Dots showing only the start of the path, so aiming still takes skill. */
    fun preview(dots: Int = 9): List<Pair<Float, Float>> {
        val s = launch(current, current.angle.toFloat(), current.power.toFloat(), Weapon.SHELL)
        return List(dots) {
            repeat(6) { s.vx += wind * WIND * STEP; s.vy += GRAVITY * STEP; s.x += s.vx * STEP; s.y += s.vy * STEP }
            s.x to s.y
        }
    }

    // ---- Computer player ----

    class Plan(val angle: Int, val power: Int, val weapon: Weapon, val shield: Boolean = false)

    /** Works out a shot by trying many, then misses on purpose depending on the level. Call on a copy. */
    fun plan(level: Level): Plan {
        val me = current
        val foe = tanks[1 - turn]
        var best = Float.MAX_VALUE
        var angle = 90; var power = 60
        fun tryShot(a: Int, p: Int) {
            val (x, y) = trace(a, p) ?: return
            val self = hypot(x - me.x, y - me.y)
            val miss = hypot(x - foe.x, y - (foe.y - BODY)) + if (self < 90) 2_000f else 0f
            if (miss < best) { best = miss; angle = a; power = p }
        }
        val facing = if (foe.x > me.x) 20..88 else 92..160
        for (a in facing step 4) for (p in 30..100 step 3) tryShot(a, p)
        val a0 = angle; val p0 = power
        for (a in a0 - 3..a0 + 3) for (p in max(MIN_POWER, p0 - 3)..min(100, p0 + 3)) tryShot(a, p)

        val shield = level != Level.EASY && me.shields > 0 && me.hp <= 60
        val slop = when (level) { Level.EASY -> 11f; Level.MEDIUM -> 6f; else -> 2.6f } / (1 + shotsThisRound / 2 * 0.25f)
        for (attempt in 0 until 12) {
            val a = (angle + (rnd.nextFloat() * 2 - 1) * slop).toInt().coerceIn(5, 175)
            val p = (power + (rnd.nextFloat() * 2 - 1) * slop).toInt().coerceIn(MIN_POWER, 100)
            val end = trace(a, p)
            if (end != null && hypot(end.first - me.x, end.second - me.y) < 110) continue // would hit itself
            return Plan(a, p, pickWeapon(me, level, best), shield)
        }
        return Plan(angle, power, Weapon.SHELL, shield)
    }

    private fun pickWeapon(me: Tank, level: Level, miss: Float): Weapon {
        val roll = rnd.nextInt(100)
        val chance = when (level) { Level.EASY -> 15; Level.MEDIUM -> 30; else -> 45 }
        return when {
            miss < 40 && roll < chance && me.ammo[Weapon.BIG.ordinal] > 0 -> Weapon.BIG
            level != Level.EASY && roll < chance + 8 && me.ammo[Weapon.HOMING.ordinal] > 0 -> Weapon.HOMING
            level != Level.EASY && roll < chance + 14 && me.ammo[Weapon.SPLITTER.ordinal] > 0 -> Weapon.SPLITTER
            roll < chance + 20 && me.ammo[Weapon.TRIPLE.ordinal] > 0 -> Weapon.TRIPLE
            else -> Weapon.SHELL
        }
    }

    /** Where a shell would land, using the same movement as a real shot. Null if it leaves the map. */
    internal fun trace(angle: Int, power: Int): Pair<Float, Float>? {
        val s = launch(current, angle.toFloat(), power.toFloat(), Weapon.SHELL)
        while (true) when (advanceShot(s)) { HIT -> return s.x to s.y; LOST -> return null }
    }

    fun copy(): Tanks = decode(encode())!!

    // ---- Saving ----

    /** Mid-shot, this is the start of that turn: a shot in the air isn't saved. */
    fun encode(): String = if (phase == Phase.FLIGHT || phase == Phase.SETTLE) lastStable else build()

    private fun build(): String = listOf(
        phase.ordinal, turn, wind, round, theme, roundWinner, starter, shotsThisRound, wins[0], wins[1],
    ).joinToString(",") + ";" + tanks.joinToString(";") { t ->
        (listOf(t.x, t.hp, t.angle, t.power, t.weapon.ordinal, t.moves, t.shields, t.shield) + t.ammo.toList()).joinToString(",")
    } + ";" + ground.joinToString(",") { it.toInt().toString() }

    companion object {
        /** The whole of the MG4's screen. */
        const val W = 1920
        /** How wide the world was up to 1.2.0. */
        private const val OLD_W = 1778
        const val H = 720
        const val TOP = 170f
        const val FLOOR = 596f
        const val MIN_POWER = 10
        const val PIVOT = 28f
        const val BARREL = 45f
        private const val BODY = 16f
        private const val REACH = 30f
        private const val SPEED = 8.15f
        private const val GRAVITY = 300f
        private const val WIND = 6f
        /** How far one drive goes, how close to the map's edge, and how close to the other tank. */
        private const val DRIVE = 70
        private const val EDGE = 45
        private const val GAP = 100
        private const val STEP = 1f / 120
        private const val FLYING = 0
        private const val HIT = 1
        private const val LOST = 2

        fun decode(s: String): Tanks? = runCatching {
            val p = s.split(';')
            val h = ints(p[0])
            var ground: List<Int> = ints(p[3])
            // Saved by 1.2.0 or older: the same land, with a little more at each end.
            val extra = if (ground.size == OLD_W) (W - OLD_W) / 2 else 0
            if (extra > 0) ground = List(extra) { ground.first() } + ground + List(extra) { ground.last() }
            require(ground.size == W && ground.all { it in 0..H })
            Tanks().apply {
                phase = Phase.values()[h[0]]
                require(phase != Phase.FLIGHT && phase != Phase.SETTLE)
                turn = h[1]; wind = h[2]; round = h[3]; theme = h[4]; roundWinner = h[5]
                starter = h[6]; shotsThisRound = h[7]; wins[0] = h[8]; wins[1] = h[9]
                require(turn in 0..1 && starter in 0..1 && theme in 0..2 && roundWinner in -1..1)
                for (i in 0..1) {
                    val t = ints(p[1 + i])
                    val x = t[0] + extra
                    require(x in 0 until W)
                    tanks[i] = Tank(x).apply {
                        hp = t[1]; angle = t[2]; power = t[3]; weapon = Weapon.values()[t[4]]
                        // Up to 1.2.0 there were five weapons, no driving and no shields.
                        val old = t.size == 5 + 5
                        if (!old) { moves = t[5]; shields = t[6]; shield = t[7] }
                        val kept = t.subList(if (old) 5 else 8, t.size)
                        require(old || kept.size == ammo.size)
                        kept.forEachIndexed { n, left -> ammo[n] = left }
                    }
                }
                ground.forEachIndexed { i, y -> this.ground[i] = y.toFloat() }
                // Saved by 1.1.0 or older, with player 0 on the left: the same match, seen the other way round.
                if (tanks[0].x < tanks[1].x) {
                    this.ground.reverse(); wind = -wind
                    for (t in tanks) { t.x = W - 1 - t.x; t.angle = 180 - t.angle }
                }
                for (t in tanks) t.y = this.ground[t.x]
                lastStable = build()
            }
        }.getOrNull()
    }
}
