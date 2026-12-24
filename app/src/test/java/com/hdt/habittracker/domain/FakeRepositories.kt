package com.hdt.habittracker.domain

import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class FakeHabitRepository : HabitRepository {
    val stored = MutableStateFlow(emptyList<Habit>())

    override fun observeHabits(): Flow<List<Habit>> = stored
    override suspend fun add(habit: Habit): Long = error("Not needed yet")
    override suspend fun update(habit: Habit) = error("Not needed yet")
    override suspend fun delete(habitId: Long) = error("Not needed yet")
}

class FakeCheckInRepository(private val clock: Clock) : CheckInRepository {
    val stored = MutableStateFlow(emptyList<CheckIn>())

    override fun observeCheckIns(): Flow<List<CheckIn>> = stored

    override suspend fun checkIn(habitId: Long) {
        val today = LocalDate.now(clock)
        stored.update { checkIns ->
            if (checkIns.any { it.habitId == habitId && it.localDate == today }) {
                checkIns
            } else {
                checkIns + CheckIn(
                    habitId = habitId,
                    localDate = today,
                    zoneId = clock.zone.id,
                    instant = clock.instant(),
                )
            }
        }
    }

    override suspend fun undoCheckIn(habitId: Long, localDate: LocalDate) =
        stored.update { checkIns ->
            checkIns.filterNot { it.habitId == habitId && it.localDate == localDate }
        }
}
