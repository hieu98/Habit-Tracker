package com.hdt.habittracker.data

import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomHabitRepository(
    private val habitDao: HabitDao,
    private val clock: Clock,
) : HabitRepository {

    override fun observeHabits(): Flow<List<Habit>> =
        habitDao.observeAll().map { habits -> habits.map { it.toDomain() } }

    override suspend fun add(habit: Habit): Long = habitDao.insert(habit.toEntity())

    override suspend fun update(habit: Habit) = habitDao.update(habit.toEntity())

    override suspend fun archive(habitId: Long) =
        habitDao.setArchivedAt(id = habitId, archivedAt = clock.instant())

    override suspend fun restore(habitId: Long) =
        habitDao.setArchivedAt(id = habitId, archivedAt = null)

    override suspend fun delete(habitId: Long) =
        habitDao.softDelete(id = habitId, deletedAt = clock.instant())
}
