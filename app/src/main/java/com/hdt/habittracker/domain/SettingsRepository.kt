package com.hdt.habittracker.domain

import kotlinx.coroutines.flow.Flow

/** [remindersOn] is for all habits at once. Each habit keeps its own reminder time. */
data class Settings(val remindersOn: Boolean = true)

interface SettingsRepository {
    val settings: Flow<Settings>

    suspend fun setRemindersOn(on: Boolean)
}
