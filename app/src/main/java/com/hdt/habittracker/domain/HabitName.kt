package com.hdt.habittracker.domain

const val MAX_HABIT_NAME_LENGTH = 40

enum class HabitNameError { EMPTY, TOO_LONG }

/** Counts code points without the surrounding spaces, so that one emoji is not two characters. */
fun habitNameLength(name: String): Int = name.trim().let { it.codePointCount(0, it.length) }

/** Null when [name] can be stored after trimming. */
fun habitNameError(name: String): HabitNameError? = when (habitNameLength(name)) {
    0 -> HabitNameError.EMPTY
    in 1..MAX_HABIT_NAME_LENGTH -> null
    else -> HabitNameError.TOO_LONG
}
