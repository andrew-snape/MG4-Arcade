package com.mg4.arcade

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.text.InputFilter
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import java.util.concurrent.Executors
import kotlin.math.min

/** One page of the app. Nothing here runs while the car is out of Park. */
abstract class Screen(val app: ArcadeView) {
    open val moving: Boolean get() = false
    open fun update(dt: Float) {}
    abstract fun draw(ui: Ui)
    /** Touches that miss every button. */
    open fun down(x: Float, y: Float) {}
    open fun drag(x: Float, y: Float) {}
    open fun up() {}
    open fun save() {}
    open fun back() { save(); app.show(MenuScreen(app)) }
}

class ArcadeView(context: Context, val store: Store, val sfx: Sfx, private val exit: () -> Unit) : View(context) {
    private val ui = Ui()
    private var screen: Screen = MenuScreen(this)
    private val thinker = Executors.newSingleThreadExecutor()
    private var lastFrame = 0L
    private var dragging = false
    private var scale = 1f; private var left = 0f; private var top = 0f

    /** Set by the activity. Anything but PARKED covers the game and freezes it. */
    var park = Park.UNKNOWN
        set(value) {
            if (field == value) return
            field = value
            letGo()
            if (value != Park.PARKED) { sfx.stopAll(); screen.save(); namesDialog?.dismiss() }
            lastFrame = 0
            invalidate()
        }
    private val open get() = park == Park.PARKED

    fun show(s: Screen) { letGo(); screen = s; invalidate() }
    fun save() = screen.save()
    private var namesDialog: AlertDialog? = null

    /** Asks for both names. Closes by itself if the car leaves Park. */
    fun askNames() {
        if (!open || namesDialog != null) return
        val fields = List(2) { p ->
            EditText(context).apply {
                hint = Store.DEFAULT_NAMES[p]
                setText(store.name(p).takeIf { it != Store.DEFAULT_NAMES[p] } ?: "")
                textSize = 30f; setTextColor(C.PLAYER[p]); setSingleLine()
                filters = arrayOf(InputFilter.LengthFilter(10))
                imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or if (p == 1) EditorInfo.IME_ACTION_NEXT else EditorInfo.IME_ACTION_DONE
            }
        }
        val row = LinearLayout(context).apply {
            setPadding(40, 20, 40, 0)
            for (f in fields.reversed()) addView(f, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        namesDialog = AlertDialog.Builder(context, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Player names").setView(row).setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ -> if (open) fields.forEachIndexed { p, f -> store.setName(p, f.text.toString()) } }
            .setOnDismissListener { namesDialog = null; invalidate() }
            .show()
        // Android's own buttons are too small to hit in a car.
        for (which in intArrayOf(AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_POSITIVE)) namesDialog?.getButton(which)?.apply {
            textSize = 28f; setTextColor(C.TEXT); isAllCaps = false
            minWidth = 200; minHeight = 88
        }
    }

    fun close() { namesDialog?.dismiss(); thinker.shutdownNow() }
    fun quit() { screen.save(); exit() }

    fun back() { if (!open || screen is MenuScreen) quit() else screen.back() }

    /**
     * Runs the computer player off the main thread. The answer is only stored here; the
     * screen picks it up in update(), which doesn't run out of Park.
     */
    fun <T> think(job: () -> T, done: (T) -> Unit) {
        thinker.execute { val r = job(); post { done(r); invalidate() } }
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0f else min(0.05f, (now - lastFrame) / 1000f)
        if (open) screen.update(dt)
        scale = min(width / W, height / H); left = (width - W * scale) / 2; top = (height - H * scale) / 2
        canvas.drawColor(C.BG)
        canvas.save(); canvas.translate(left, top); canvas.scale(scale, scale); canvas.clipRect(0f, 0f, W, H)
        ui.begin(canvas)
        if (open) screen.draw(ui) else drawLock()
        canvas.restore()
        lastFrame = if (open && screen.moving) now else 0
        if (lastFrame != 0L) postInvalidateOnAnimation()
    }

    private fun drawLock() {
        ui.rect(W / 2 - 70, 90f, W / 2 + 70, 230f, C.PLAYER[0], 24f)
        ui.text("P", W / 2, 160f, 110f)
        if (park == Park.NOT_PARKED) {
            ui.text("Paused", W / 2, 310f, 72f)
            ui.text("Put the car in Park to keep playing. Your game is saved.", W / 2, 390f, 34f, C.DIM, heavy = false)
        } else {
            ui.text("Checking for Park", W / 2, 310f, 72f)
            ui.text("Games stay locked until the car says it's in Park.", W / 2, 390f, 34f, C.DIM, heavy = false)
        }
        ui.button("exit", W / 2 - 170, 480f, 340f, 110f, "Close", size = 38f) { quit() }
    }

    private val repeat = object : Runnable {
        override fun run() {
            val b = ui.buttons.firstOrNull { it.id == ui.pressed && it.repeats } ?: return
            b.action(); invalidate(); postDelayed(this, 70)
        }
    }

    private fun letGo() { removeCallbacks(repeat); ui.pressed = null; if (dragging) screen.up(); dragging = false }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = (e.x - left) / scale; val y = (e.y - top) / scale
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val b = ui.buttons.lastOrNull { it.box.contains(x, y) }
                if (b != null) { ui.pressed = b.id; if (b.repeats) { b.action(); postDelayed(repeat, 400) } }
                else if (open) { dragging = true; screen.down(x, y) }
            }
            MotionEvent.ACTION_MOVE -> if (dragging && open) screen.drag(x, y)
            MotionEvent.ACTION_UP -> {
                val b = ui.buttons.firstOrNull { it.id == ui.pressed }
                letGo()
                if (b != null && !b.repeats && b.box.contains(x, y)) { if (open) sfx.play(Sfx.Id.CLICK); b.action() }
            }
            MotionEvent.ACTION_CANCEL -> letGo()
        }
        invalidate()
        return true
    }

    companion object { const val W = 1778f; const val H = 720f }
}
