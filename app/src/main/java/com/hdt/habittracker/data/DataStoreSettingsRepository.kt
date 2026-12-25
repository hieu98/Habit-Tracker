package com.hdt.habittracker.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hdt.habittracker.domain.Settings
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val RemindersOnKey = booleanPreferencesKey("reminders_on")
private val ThemeKey = stringPreferencesKey("theme")

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<Settings> = dataStore.data
        .map { preferences ->
            val default = Settings()
            Settings(
                remindersOn = preferences[RemindersOnKey] ?: default.remindersOn,
                theme = ThemeMode.entries.find { it.name == preferences[ThemeKey] } ?: default.theme,
            )
        }
        .distinctUntilChanged()

    override suspend fun setRemindersOn(on: Boolean) {
        dataStore.edit { it[RemindersOnKey] = on }
    }

    override suspend fun setTheme(theme: ThemeMode) {
        dataStore.edit { it[ThemeKey] = theme.name }
    }
}
