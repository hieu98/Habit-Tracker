package com.hdt.habittracker.domain

import kotlinx.coroutines.flow.Flow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** [remindersOn] is for all habits at once. Each habit keeps its own reminder time. */
data class Settings(
    val remindersOn: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
)

interface SettingsRepository {
    val settings: Flow<Settings>

    suspend fun setRemindersOn(on: Boolean)

    suspend fun setTheme(theme: ThemeMode)
}
