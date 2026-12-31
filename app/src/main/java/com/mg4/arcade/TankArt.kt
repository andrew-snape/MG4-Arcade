package com.mg4.arcade

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private val DARK = Color.rgb(16, 20, 31)
private val TRACK = Color.rgb(28, 32, 44)
private val WHEEL = Color.rgb(120, 128, 145)
private fun poly(vararg p: Float) = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }

/** Each style's hull and turret as one shape, so a pattern can be painted across both. */
private val BODIES: Map<Style, Path> = Style.values().associateWith { s ->
    val cw = Path.Direction.CW
    fun box(p: Path, l: Float, t: Float, r: Float, b: Float, round: Float) = p.addRoundRect(l, t, r, b, round, round, cw)
    val hull = Path(); val turret = Path()
    when (s) {
        Style.CLASSIC -> { box(hull, -22f, -18f, 22f, -7f, 4f); turret.addCircle(0f, -18f, 11f, cw) }
        Style.HEAVY -> { box(hull, -26f, -19f, 26f, -7f, 2f); box(turret, -15f, -31f, 15f, -16f, 3f) }
        Style.SCOUT -> { hull.set(poly(-25f, -9f, -14f, -20f, 14f, -20f, 25f, -9f)); turret.addCircle(0f, -20f, 8f, cw) }
        Style.TWIN -> { box(hull, -22f, -17f, 22f, -7f, 5f); turret.set(poly(-15f, -16f, -10f, -29f, 10f, -29f, 15f, -16f)) }
        Style.MONSTER -> { box(hull, -21f, -25f, 21f, -13f, 4f); turret.addCircle(0f, -24f, 9f, cw) }
        Style.HOVER -> { hull.addOval(-28f, -20f, 28f, -6f, cw); turret.addCircle(0f, -18f, 11f, cw) }
    }
    hull.op(turret, Path.Op.UNION); hull
}

private val STAR = Path().apply {
    for (n in 0 until 10) {
        val a = n * PI.toFloat() / 5 - PI.toFloat() / 2; val r = if (n % 2 == 0) 1f else 0.45f
        if (n == 0) moveTo(cos(a) * r, sin(a) * r) else lineTo(cos(a) * r, sin(a) * r)
    }
    close()
}

fun drawStar(ui: Ui, x: Float, y: Float, r: Float, color: Int) {
    val c = ui.canvas
    c.save(); c.translate(x, y); c.scale(r, r)
    ui.paint.style = Paint.Style.FILL; ui.paint.color = color; c.drawPath(STAR, ui.paint)
    c.restore()
}

/**
 * (x, y) is the middle of the tracks' underside. Angle: 0 right, 90 up, 180 left.
 * Lean, in degrees clockwise, turns the tank about its barrel's pivot to sit on a slope.
 * Every style's barrel turns about the same point and is the same length, to match where shots start.
 */
fun drawTank(ui: Ui, x: Float, y: Float, angle: Float, look: Look, k: Float = 1f, lean: Float = 0f) {
    val c = ui.canvas; val col = look.rgb; val s = look.style
    c.save(); c.translate(x, y); c.scale(k, k); c.rotate(lean, 0f, -20f)

    val a = (angle + lean) * PI.toFloat() / 180; val dx = cos(a); val dy = -sin(a)
    fun barrel(off: Float, width: Float) {
        val ox = -dy * off; val oy = dx * off - 20
        ui.line(ox, oy, ox + dx * 32, oy + dy * 32, DARK, width + 3)
        ui.line(ox, oy, ox + dx * 32, oy + dy * 32, C.shade(col, 0.6f), width)
    }
    when (s) {
        Style.HEAVY -> { barrel(0f, 9f); ui.line(dx * 28, dy * 28 - 20, dx * 32, dy * 32 - 20, C.shade(col, 0.45f), 13f) }
        Style.SCOUT -> barrel(0f, 5f)
        Style.TWIN -> { barrel(-4.5f, 5f); barrel(4.5f, 5f) }
        Style.HOVER -> { barrel(0f, 6f); ui.circle(dx * 32, dy * 32 - 20, 5f, Color.rgb(150, 240, 255)) }
        else -> barrel(0f, 8f)
    }

    if (s == Style.HOVER) for (n in 0..2) ui.rect(-18f + n * 4, -7f + n * 2.5f, 18f - n * 4, -3f + n * 2.5f, Color.argb(210 - n * 55, 120, 235, 255), 3f)
    val body = BODIES.getValue(s); val p = ui.paint
    p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = DARK; c.drawPath(body, p)
    p.style = Paint.Style.FILL; p.color = col; c.drawPath(body, p)
    if (look.pattern != Pattern.PLAIN) { c.save(); c.clipPath(body); paintPattern(ui, look); c.restore() }

    fun wheels(xs: FloatArray, y0: Float, r: Float) { for (w in xs) { ui.circle(w, y0, r, TRACK); ui.circle(w, y0, r * 0.5f, WHEEL) } }
    when (s) {
        Style.CLASSIC, Style.TWIN -> { ui.rect(-25f, -10f, 25f, 0f, TRACK, 5f); for (n in -2..2) ui.circle(n * 9f, -5f, 3f, WHEEL) }
        Style.HEAVY -> { ui.rect(-28f, -11f, 28f, 0f, TRACK, 4f); for (n in -3..3) ui.circle(n * 7.5f, -4.5f, 2.6f, WHEEL); ui.rect(-28f, -12f, 28f, -8f, C.shade(col, 0.6f), 1f) }
        Style.SCOUT -> wheels(floatArrayOf(-17f, 0f, 17f), -6.5f, 6.5f)
        Style.MONSTER -> wheels(floatArrayOf(-16f, 16f), -11f, 11f)
        Style.HOVER -> for (n in -2..2) ui.circle(n * 10f, -12f, 1.8f, Color.WHITE)
    }
    c.restore()
}

private fun paintPattern(ui: Ui, look: Look) {
    val accent = C.shade(look.rgb, 0.5f)
    when (look.pattern) {
        Pattern.STRIPES -> for (n in -4..4) ui.line(n * 10f - 6, 0f, n * 10f + 8, -34f, accent, 4f)
        Pattern.CHECKS -> for (r in 0..6) for (n in -6..5) if ((r + n) % 2 == 0) ui.rect(n * 5f, -r * 5f - 5, n * 5f + 5, -r * 5f, accent)
        Pattern.CAMO -> {
            for ((x, y, r) in CAMO) ui.circle(x, y, r, accent)
            for ((x, y, r) in CAMO) ui.circle(-x + 5, y - 3, r * 0.7f, C.shade(look.rgb, 0.74f))
        }
        Pattern.STAR -> drawStar(ui, 0f, -18f, 9f, C.ink(look.rgb))
        Pattern.PLAIN -> Unit
    }
}
private val CAMO = listOf(Triple(-19f, -13f, 5f), Triple(-6f, -24f, 5f), Triple(1f, -13f, 4.5f), Triple(17f, -17f, 5f), Triple(9f, -28f, 4f))

/** Where one shot has been. A point every few pixels, however fast the screen is drawing. */
class Flight {
    val xs = FloatArray(700); val ys = FloatArray(700)
    var n = 0; private set
    fun add(x: Float, y: Float) {
        if (n == xs.size || (n > 0 && hypot(x - xs[n - 1], y - ys[n - 1]) < 8f)) return
        xs[n] = x; ys[n] = y; n++
    }
}

private val hsv = floatArrayOf(0f, 0.75f, 1f)

/** The tail behind a shot: newest points last. */
fun drawTrail(ui: Ui, f: Flight, trail: Trail, color: Int) {
    val tail = min(f.n, 90)
    for (i in f.n - tail until f.n) {
        val age = f.n - 1 - i; val alpha = 230 - age * 230 / 90
        when (trail) {
            Trail.DOTS -> if (i % 3 == 0) ui.circle(f.xs[i], f.ys[i], 5f, C.fade(color, alpha))
            Trail.SMOKE -> if (i % 2 == 0) ui.circle(f.xs[i], f.ys[i] - age * 0.15f, 4f + min(age, 60) * 0.2f, C.fade(Color.LTGRAY, alpha / 2))
            Trail.RAINBOW -> if (i > 0) { hsv[0] = i * 7f % 360; ui.line(f.xs[i - 1], f.ys[i - 1], f.xs[i], f.ys[i], Color.HSVToColor(alpha, hsv), 9f) }
            Trail.STARS -> if (i % 5 == 0) drawStar(ui, f.xs[i], f.ys[i] + if (i % 2 == 0) 5 else -5, 10f - age * 0.06f, C.fade(C.GOLD, alpha))
        }
    }
}
