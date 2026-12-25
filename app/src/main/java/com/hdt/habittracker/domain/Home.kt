package com.hdt.habittracker.domain

import java.time.LocalDate

/**
 * What Home shows on [date]. [groups] has no empty group, so it is empty when there is no habit.
 *
 * [streak], [bestStreak], [freezes], [doneDays] and [coveredDays] are about the overall streak, so
 * they include the check-ins of archived and deleted habits.
 *
 * [firstDay] is when the user started: the first habit created or the first check-in, whichever is
 * earlier. No day before it counts as missed.
 */
data class Home(
    val date: LocalDate,
    val groups: List<HomeGroup>,
    val streak: Int = 0,
    val freezes: Int = 0,
    val doneDays: Set<LocalDate> = emptySet(),
    val coveredDays: Map<LocalDate, CoveredDay> = emptyMap(),
    val bestStreak: Int = 0,
    val firstDay: LocalDate? = null,
) {
    val totalCount: Int = groups.sumOf { it.habits.size }
    val doneCount: Int = groups.sumOf { group -> group.habits.count { it.isDone } }
}

data class HomeGroup(
    val timeOfDay: TimeOfDay,
    val habits: List<HomeHabit>,
)

data class HomeHabit(
    val habit: Habit,
    val streak: Int,
    val isDone: Boolean,
    val bestStreak: Int = 0,
)
