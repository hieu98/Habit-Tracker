package com.hdt.habittracker.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.hdt.habittracker.domain.Settings
import com.hdt.habittracker.domain.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val RemindersOnKey = booleanPreferencesKey("reminders_on")

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<Settings> = dataStore.data
        .map { Settings(remindersOn = it[RemindersOnKey] ?: Settings().remindersOn) }
        .distinctUntilChanged()

    override suspend fun setRemindersOn(on: Boolean) {
        dataStore.edit { it[RemindersOnKey] = on }
    }
}
