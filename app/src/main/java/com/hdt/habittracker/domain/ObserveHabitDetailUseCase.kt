package com.hdt.habittracker.domain

import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull

class ObserveHabitDetailUseCase(
    private val habits: HabitRepository,
    private val checkIns: CheckInRepository,
    private val clock: Clock,
) {

    /** Emits nothing while the habit does not exist. */
    operator fun invoke(habitId: Long, today: Flow<LocalDate>): Flow<HabitDetail> =
        combine(today, habits.observeHabits(), checkIns.observeCheckIns()) { date, habits, checkIns ->
            habits.find { it.id == habitId }?.let { createDetail(it, date, checkIns) }
        }.filterNotNull()

    private fun createDetail(habit: Habit, today: LocalDate, checkIns: List<CheckIn>): HabitDetail {
        // The check-ins of every habit decide which days a freeze or travel covers.
        val streaks = StreakCalculator.calculate(checkIns, clock.instant(), clock.zone)
        return HabitDetail(
            habit = habit,
            today = today,
            streak = streaks.habitStreaks[habit.id] ?: 0,
            bestStreak = streaks.habitBestStreaks[habit.id] ?: 0,
            doneDays = checkIns.filter { it.habitId == habit.id }.map { it.localDate }.toSet(),
            coveredDays = streaks.coveredDays,
        )
    }
}
