package com.mg4.arcade

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface

object C {
    val BG = Color.parseColor("#10141F")
    val PANEL = Color.parseColor("#1D2638")
    val KEY = Color.parseColor("#31405E")
    val TEXT = Color.WHITE
    val DIM = Color.parseColor("#B4BED2")
    val GO = Color.parseColor("#2F9E5B")
    val STOP = Color.parseColor("#C23B4B")
    val GOLD = Color.parseColor("#FFD166")
    /** Blue and orange stay easy to tell apart for people who are colour-blind. */
    val PLAYER = intArrayOf(Color.parseColor("#3D9BFF"), Color.parseColor("#FF9A3D"))

    /** Black or white, whichever is easier to read on this colour. */
    fun ink(c: Int) = if (Color.red(c) * 0.3f + Color.green(c) * 0.59f + Color.blue(c) * 0.11f > 150) Color.rgb(16, 20, 31) else TEXT
    fun fade(c: Int, alpha: Int) = Color.argb(alpha.coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))
    fun shade(c: Int, f: Float) = Color.rgb(
        (Color.red(c) * f).toInt().coerceIn(0, 255), (Color.green(c) * f).toInt().coerceIn(0, 255), (Color.blue(c) * f).toInt().coerceIn(0, 255),
    )
}

/**
 * Drawing helpers in a fixed 1920 x 720 space, scaled to whatever the car gives us.
 * Buttons are declared as they are drawn; the last frame's list is what touches are checked against.
 */
class Ui {
    class Button(val id: String, val box: RectF, val repeats: Boolean, val action: () -> Unit)

    lateinit var canvas: Canvas
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val buttons = mutableListOf<Button>()
    var pressed: String? = null
    private val bold = Typeface.create("sans-serif-black", Typeface.NORMAL)
    private val plain = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    fun begin(c: Canvas) { canvas = c; buttons.clear() }

    fun rect(l: Float, t: Float, r: Float, b: Float, color: Int, round: Float = 0f) {
        paint.style = Paint.Style.FILL; paint.color = color
        canvas.drawRoundRect(l, t, r, b, round, round, paint)
    }

    fun circle(x: Float, y: Float, r: Float, color: Int) { paint.style = Paint.Style.FILL; paint.color = color; canvas.drawCircle(x, y, r, paint) }

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, width: Float) {
        paint.style = Paint.Style.STROKE; paint.color = color; paint.strokeWidth = width; paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(x1, y1, x2, y2, paint)
    }

    fun ring(x: Float, y: Float, r: Float, color: Int, width: Float) {
        paint.style = Paint.Style.STROKE; paint.color = color; paint.strokeWidth = width; canvas.drawCircle(x, y, r, paint)
    }

    /** Text centred on y. Shrinks if it is wider than [max]. */
    fun text(s: String, x: Float, y: Float, size: Float, color: Int = C.TEXT, align: Paint.Align = Paint.Align.CENTER, heavy: Boolean = true, max: Float = 0f) {
        paint.style = Paint.Style.FILL; paint.color = color; paint.textAlign = align
        paint.typeface = if (heavy) bold else plain; paint.textSize = size
        val w = paint.measureText(s)
        if (max > 0 && w > max) paint.textSize = size * max / w
        canvas.drawText(s, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }

    /** A chunky raised key, 90s style. Sinks while pressed. */
    fun button(
        id: String, l: Float, t: Float, w: Float, h: Float, label: String, color: Int = C.KEY, size: Float = 30f,
        sub: String? = null, selected: Boolean = false, enabled: Boolean = true, repeats: Boolean = false, action: () -> Unit,
    ) {
        val down = pressed == id && enabled
        val face = if (enabled) color else C.shade(C.PANEL, 1.1f)
        rect(l, t, l + w, t + h, C.shade(face, 0.5f), 12f)
        if (!down) rect(l, t, l + w, t + h - 7, C.shade(face, 1.35f), 12f)
        val o = if (down) 5f else 0f
        rect(l + 4, t + 4 + o, l + w - 4, t + h - 9 + o, face, 9f)
        if (selected) { paint.style = Paint.Style.STROKE; paint.strokeWidth = 5f; paint.color = C.GOLD; canvas.drawRoundRect(l + 2, t + 2, l + w - 2, t + h - 2, 12f, 12f, paint) }
        val ink = if (enabled) C.ink(face) else C.shade(C.DIM, 0.65f)
        val cy = t + h / 2 - 3 + o
        if (sub == null) text(label, l + w / 2, cy, size, ink, max = w - 24)
        else { text(label, l + w / 2, cy - 15, size, ink, max = w - 24); text(sub, l + w / 2, cy + 20, 22f, ink, heavy = false, max = w - 20) }
        if (enabled) buttons.add(Button(id, RectF(l, t, l + w, t + h), repeats, action))
    }
}
