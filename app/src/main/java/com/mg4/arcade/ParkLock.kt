package com.mg4.arcade

enum class Park { PARKED, NOT_PARKED, UNKNOWN }

/**
 * Decides whether games may run. Starts locked, and only a recent "P" unlocks it: a missing,
 * failed or stuck gear read counts as unknown, which is locked.
 */
class ParkLock(private val staleAfterMs: Long = 2_500) {
    private var last = Park.UNKNOWN
    private var lastAt = 0L

    fun onRead(gear: Int?, now: Long) {
        last = when (gear) { 1 -> Park.PARKED; 2, 3, 4 -> Park.NOT_PARKED; else -> Park.UNKNOWN }
        lastAt = now
    }

    fun reset() { last = Park.UNKNOWN }

    fun state(now: Long): Park = if (now - lastAt > staleAfterMs) Park.UNKNOWN else last
}
