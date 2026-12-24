package com.mg4.arcade

/** Who plays second: another person, or the car at one of three levels. */
enum class Level(val label: String) { HUMAN("2 players"), EASY("Easy"), MEDIUM("Medium"), HARD("Hard") }

internal fun ints(s: String): MutableList<Int> =
    if (s.isEmpty()) mutableListOf() else s.split(',').map { it.toInt() }.toMutableList()
