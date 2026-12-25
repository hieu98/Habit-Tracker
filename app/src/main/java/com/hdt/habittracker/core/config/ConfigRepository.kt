package com.hdt.habittracker.core.config

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private val FETCH_TIMEOUT = 2.seconds
private val NoMonetizationKey = booleanPreferencesKey("no_monetization")

/** The only source of [AppConfig]. The value changes in [load] and nowhere else. */
class ConfigRepository(
    private val remote: RemoteValues,
    private val dataStore: DataStore<Preferences>,
    private val isDebug: Boolean,
) {
    private val mutex = Mutex()
    private var config: AppConfig? = null

    /**
     * Once per start of the app, during the splash screen. [noMonetization] turns ads and the
     * paywall off or on in debug builds, null keeps the stored choice.
     */
    suspend fun load(noMonetization: Boolean?) = mutex.withLock {
        if (isDebug && noMonetization != null) {
            dataStore.edit { it[NoMonetizationKey] = noMonetization }
        }
        withTimeoutOrNull(FETCH_TIMEOUT) { remote.fetchAndActivate() }
        config = readActive()
    }

    /** Waits for a running [load]. Android can also restore a later screen without any [load]. */
    suspend fun current(): AppConfig = mutex.withLock {
        config ?: readActive().also { config = it }
    }

    private suspend fun readActive(): AppConfig {
        val active = AppConfig.from(remote.active())
        val noMonetization = isDebug && dataStore.data.first()[NoMonetizationKey] == true
        return if (noMonetization) active.copy(adsEnabled = false, paywallEnabled = false) else active
    }
}
