package com.hdt.habittracker.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.hdt.habittracker.domain.OnboardingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val DoneKey = booleanPreferencesKey("onboarding_done")

class DataStoreOnboardingRepository(
    private val dataStore: DataStore<Preferences>,
) : OnboardingRepository {

    override val isDone: Flow<Boolean> = dataStore.data.map { it[DoneKey] ?: false }

    override suspend fun setDone() {
        dataStore.edit { it[DoneKey] = true }
    }
}
