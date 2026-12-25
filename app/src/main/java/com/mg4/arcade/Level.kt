package com.mg4.arcade

/** Who plays second: another person, or the car at one of three levels. */
enum class Level(val label: String) { HUMAN("2 players"), EASY("Easy"), MEDIUM("Medium"), HARD("Hard") }

/** Tidies a typed name: one line, at most ten characters, never blank. */
internal fun cleanName(typed: String, fallback: String): String =
    typed.filter { !it.isISOControl() }.trim().take(10).trim().ifEmpty { fallback }

internal fun ints(s: String): MutableList<Int> =
    if (s.isEmpty()) mutableListOf() else s.split(',').map { it.toInt() }.toMutableList()
