package com.hdt.habittracker.domain

import kotlinx.coroutines.flow.Flow

interface HabitRepository {

    /** Every habit that is not deleted, archived ones included, by [Habit.sortOrder]. */
    fun observeHabits(): Flow<List<Habit>>

    /** Returns the id of the stored habit. */
    suspend fun add(habit: Habit): Long

    suspend fun update(habit: Habit)

    /** Hides the habit from Home. Its check-ins stay so the overall streak does not drop. */
    suspend fun archive(habitId: Long)

    suspend fun restore(habitId: Long)

    /** Soft delete: the habit's check-ins stay so the overall streak does not drop. */
    suspend fun delete(habitId: Long)
}
