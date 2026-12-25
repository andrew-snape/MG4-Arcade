package com.mg4.arcade

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val gate = SaicGearGate()
    private val lock = ParkLock()
    private val handler = Handler(Looper.getMainLooper())
    private val reader = Executors.newSingleThreadExecutor()
    private var reading = false
    private var visit = 0
    private lateinit var view: ArcadeView
    private lateinit var sfx: Sfx

    private val poll = object : Runnable {
        override fun run() {
            gate.connect(this@MainActivity) // does nothing if already connected
            if (!reading) {
                reading = true
                val started = SystemClock.elapsedRealtime()
                val thisVisit = visit
                reader.execute {
                    val gear = gate.readGear()
                    handler.post {
                        reading = false
                        // Timed from when the read began, so a slow answer counts as old.
                        if (thisVisit == visit) { lock.onRead(gear, started); apply() }
                    }
                }
            }
            apply()
            handler.postDelayed(this, POLL_MS)
        }
    }

    private fun apply() { view.park = lock.state(SystemClock.elapsedRealtime()) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val store = Store(this)
        sfx = Sfx(store.sound)
        view = ArcadeView(this, store, sfx) { finish() }
        setContentView(view)
    }

    /** The whole screen: MG's side bar and banner go away. A swipe from the edge shows them for a moment. */
    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(focus: Boolean) {
        super.onWindowFocusChanged(focus)
        if (focus) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    override fun onStart() { super.onStart(); visit++; handler.post(poll) }

    override fun onStop() {
        super.onStop()
        visit++
        handler.removeCallbacks(poll)
        view.save()
        lock.reset(); apply()
        gate.disconnect(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        reader.shutdownNow(); view.close(); sfx.release()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = view.back()

    private companion object { const val POLL_MS = 500L }
}
