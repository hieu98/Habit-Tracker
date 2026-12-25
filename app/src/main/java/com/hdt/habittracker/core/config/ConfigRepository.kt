package com.hdt.habittracker.core.config

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private val FETCH_TIMEOUT = 2.seconds

/** A reminder can start the process hours before the user opens the app. */
private val EARLY_FETCH_MAX_AGE = 1.minutes
private val NoMonetizationKey = booleanPreferencesKey("no_monetization")

/** The only source of [AppConfig]. The value changes in [load] and nowhere else. */
class ConfigRepository(
    private val remote: RemoteValues,
    private val dataStore: DataStore<Preferences>,
    private val isDebug: Boolean,
) {
    private class EarlyFetch(val job: Job, val startedAt: TimeMark)

    private val mutex = Mutex()
    private var config: AppConfig? = null

    /** The `ad_network` extra of this start, only for debug builds. Set it before [stored] and [load]. */
    @Volatile
    var onlyNetwork: String? = null

    @Volatile
    private var earlyFetch: EarlyFetch? = null

    /** From the start of the process, so that [load] has less to wait for. */
    fun startFetch(scope: CoroutineScope) {
        earlyFetch = EarlyFetch(scope.async { fetch() }, TimeSource.Monotonic.markNow())
    }

    /** What the last start of the app has left. Does not wait for the network. For [noMonetization] see [load]. */
    suspend fun stored(noMonetization: Boolean? = null): AppConfig = readActive(noMonetization)

    /**
     * Once per start of the app, during the splash screen. [noMonetization] turns ads and the
     * paywall off or on in debug builds, null keeps the stored choice.
     */
    suspend fun load(noMonetization: Boolean?) = mutex.withLock {
        if (isDebug && noMonetization != null) {
            dataStore.edit { it[NoMonetizationKey] = noMonetization }
        }
        val early = earlyFetch?.takeIf { it.startedAt.elapsedNow() < EARLY_FETCH_MAX_AGE }
        // The next start of the app in the same process needs a fetch of its own.
        earlyFetch = null
        if (early != null) early.job.join() else fetch()
        config = readActive()
    }

    /** Waits for a running [load]. Android can also restore a later screen without any [load]. */
    suspend fun current(): AppConfig = mutex.withLock {
        config ?: readActive().also { config = it }
    }

    private suspend fun fetch() {
        withTimeoutOrNull(FETCH_TIMEOUT) { remote.fetchAndActivate() }
    }

    private suspend fun readActive(noMonetization: Boolean? = null): AppConfig {
        var active = AppConfig.from(remote.active())
        if (isDebug) {
            active = active.copy(
                adSplash = active.adSplash.only(onlyNetwork, DefaultSplashSlot),
                adRewardFreeze = active.adRewardFreeze.only(onlyNetwork, DefaultRewardFreezeSlot),
            )
        }
        val isOff = isDebug && (noMonetization ?: dataStore.data.first()[NoMonetizationKey]) == true
        return if (isOff) active.copy(adsEnabled = false, paywallEnabled = false) else active
    }
}
