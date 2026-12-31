package com.mg4.arcade

import android.content.Context

/** Saved matches, scores and the sound setting. Stays on the car's screen unit. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("arcade", Context.MODE_PRIVATE)

    var sound: Boolean
        get() = prefs.getBoolean("sound", true)
        set(v) = prefs.edit().putBoolean("sound", v).apply()

    /** Everyone's profiles. The first two start with the names typed into 1.2.0 or older. */
    val family: Family = Family.decode(prefs.getString("family", null) ?: "")
        ?: Family.fresh(List(2) { cleanName(prefs.getString("name$it", "") ?: "", DEFAULT_NAMES[it]) })
    fun saveFamily() = prefs.edit().putString("family", family.encode()).apply()

    fun name(player: Int): String = family.at(player).name
    /** What to call a player in this kind of game. */
    fun label(player: Int, level: Level): String =
        if (level == Level.HUMAN || player == 0) name(player) else "The car"

    class Saved(val level: Level, val score: IntArray, val game: String, private val who: List<Int>) {
        /** Puts the people who were playing back in their seats, if their profiles are still here. */
        fun reseat(family: Family) = who.forEachIndexed { seat, id -> if (seat == 0 || level == Level.HUMAN) family.seat(seat, id) }
        fun name(player: Int, family: Family) = (who.getOrNull(player)?.let(family::find) ?: family.at(player)).name
    }

    fun put(name: String, level: Level, score: IntArray, game: String) =
        prefs.edit().putString(name, "${level.name}|${score.joinToString(",")}|$game|${family.at(0).id},${family.at(1).id}").apply()

    fun get(name: String): Saved? = runCatching {
        val p = prefs.getString(name, null)!!.split('|')
        Saved(Level.valueOf(p[0]), ints(p[1]).toIntArray().also { require(it.size == 2) }, p[2], p.getOrNull(3)?.let(::ints) ?: emptyList())
    }.getOrNull()

    companion object { val DEFAULT_NAMES = arrayOf("Blue", "Orange") }
}
