package com.hdt.habittracker.data.model

data class Habit(
    val id: Long,
    val name: String,
    val completedDays: Set<Long> = emptySet()
) {
    fun isDoneOn(day: Long): Boolean = day in completedDays

    /** Consecutive completed days ending at [day]; a not-yet-done [day] does not break the streak. */
    fun streakOn(day: Long): Int {
        val end = if (isDoneOn(day)) day else day - 1
        return generateSequence(end) { it - 1 }.takeWhile { it in completedDays }.count()
    }
}
