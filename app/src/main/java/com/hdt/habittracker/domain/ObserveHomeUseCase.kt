package com.hdt.habittracker.domain

import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class ObserveHomeUseCase(
    private val habits: HabitRepository,
    private val checkIns: CheckInRepository,
    private val clock: Clock,
) {

    operator fun invoke(today: Flow<LocalDate>): Flow<Home> =
        combine(
            today,
            habits.observeHabits(),
            checkIns.observeCheckIns(),
            checkIns.observeFreezeDates(),
            ::createHome,
        )

    private fun createHome(
        today: LocalDate,
        habits: List<Habit>,
        checkIns: List<CheckIn>,
        freezeDates: List<LocalDate>,
    ): Home {
        // Every check-in counts here: archived and deleted habits still hold the overall streak.
        val streaks = StreakCalculator.calculate(checkIns, clock.instant(), clock.zone, freezeDates)
        val doneIds = checkIns.filter { it.localDate == today }.map { it.habitId }.toSet()
        val groups = habits
            .filter { it.archivedAt == null }
            .groupBy(
                keySelector = { it.timeOfDay },
                valueTransform = { habit ->
                    HomeHabit(
                        habit = habit,
                        streak = streaks.habitStreaks[habit.id] ?: 0,
                        isDone = habit.id in doneIds,
                        bestStreak = streaks.habitBestStreaks[habit.id] ?: 0,
                    )
                },
            )
            .toSortedMap()
            .map { (timeOfDay, groupHabits) -> HomeGroup(timeOfDay, groupHabits) }
        return Home(
            date = today,
            groups = groups,
            streak = streaks.current,
            freezes = streaks.freezes,
            doneDays = checkIns.map { it.localDate }.toSet(),
            coveredDays = streaks.coveredDays,
            bestStreak = streaks.best,
            firstDay = (habits.map { it.createdDate } + checkIns.map { it.localDate }).minOrNull(),
        )
    }
}
