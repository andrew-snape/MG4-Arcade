package com.mg4.arcade

import android.content.Context

/** Saved matches, scores and the sound setting. Stays on the car's screen unit. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("arcade", Context.MODE_PRIVATE)

    var sound: Boolean
        get() = prefs.getBoolean("sound", true)
        set(v) = prefs.edit().putBoolean("sound", v).apply()

    /** Names for two-player games. */
    fun name(player: Int): String = cleanName(prefs.getString("name$player", "") ?: "", DEFAULT_NAMES[player])
    fun setName(player: Int, typed: String) = prefs.edit().putString("name$player", cleanName(typed, "")).apply()
    /** What to call a player in this kind of game. */
    fun label(player: Int, level: Level): String =
        if (level == Level.HUMAN) name(player) else if (player == 0) "You" else "The car"

    class Saved(val level: Level, val score: IntArray, val game: String)

    fun put(name: String, level: Level, score: IntArray, game: String) =
        prefs.edit().putString(name, "${level.name}|${score.joinToString(",")}|$game").apply()

    fun get(name: String): Saved? = runCatching {
        val p = prefs.getString(name, null)!!.split('|')
        Saved(Level.valueOf(p[0]), ints(p[1]).toIntArray().also { require(it.size == 2) }, p[2])
    }.getOrNull()

    companion object { val DEFAULT_NAMES = arrayOf("Blue", "Orange") }
}
