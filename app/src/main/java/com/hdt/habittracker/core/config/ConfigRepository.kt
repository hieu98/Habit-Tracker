package com.hdt.habittracker.core.config

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hdt.habittracker.domain.AdNetworkId
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private val FETCH_TIMEOUT = 2.seconds

/** A reminder can start the process hours before the user opens the app. */
private val EARLY_FETCH_MAX_AGE = 1.minutes
private val NoMonetizationKey = booleanPreferencesKey("no_monetization")
private val NetworkKey = stringPreferencesKey("debug_ad_network")

/** The only source of [AppConfig]. The value changes in [load] and [setMonetizationOff] only. */
class ConfigRepository(
    private val remote: RemoteValues,
    private val dataStore: DataStore<Preferences>,
    private val isDebug: Boolean,
) {
    private class EarlyFetch(val job: Job, val startedAt: TimeMark)

    private val mutex = Mutex()
    private var config: AppConfig? = null
    private val fetched = MutableStateFlow<AppConfig?>(null)

    /** The `ad_network` extra of this start, only for debug builds. Set it before [stored] and [load]. */
    @Volatile
    var onlyNetwork: String? = null

    @Volatile
    private var earlyFetch: EarlyFetch? = null

    /** The picked network of this start: a new pick waits for the next one. */
    private class Picked(val network: String?)

    @Volatile
    private var picked: Picked? = null

    /** Call it for a new start of the app, before [stored]. */
    fun newStart() {
        picked = null
    }

    /** For the test tools. Null follows Remote Config. Debug builds only. */
    suspend fun pickNetwork(network: AdNetworkId?) {
        dataStore.edit {
            if (network == null) it.remove(NetworkKey) else it[NetworkKey] = network.name.lowercase()
        }
    }

    /** What [pickNetwork] has stored, also before the next start applies it. */
    suspend fun pickedNetwork(): AdNetworkId? {
        val name = dataStore.data.first()[NetworkKey]
        return AdNetworkId.entries.find { it.name.lowercase() == name }
    }

    /** The `Turn off ads and paywall` switch of the test tools. Works at once. */
    suspend fun setMonetizationOff(isOff: Boolean) = mutex.withLock {
        dataStore.edit { it[NoMonetizationKey] = isOff }
        config = readActive().also { fetched.value = it }
    }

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
        config = readActive().also { fetched.value = it }
    }

    /** The config of the last start, and after it every one that [load] brings. */
    fun changes(noMonetization: Boolean?): Flow<AppConfig> = flow {
        // From an earlier start in the same process, which had its own noMonetization.
        val old = fetched.value
        emit(stored(noMonetization))
        emitAll(fetched.filterNotNull().filter { it !== old })
    }

    /** For a fetch that ran without a network: [load] fetches again then. */
    fun dropEarlyFetch() {
        earlyFetch = null
    }

    /** True when the `no_monetization` switch of the debug build is on. */
    suspend fun isMonetizationOff(noMonetization: Boolean? = null) =
        isDebug && (noMonetization ?: dataStore.data.first()[NoMonetizationKey]) == true

    /** Waits for a running [load]. Android can also restore a later screen without any [load]. */
    suspend fun current(): AppConfig = mutex.withLock {
        config ?: readActive().also { config = it }
    }

    /** [current], and after it every config that takes its place. */
    fun updates(): Flow<AppConfig> = flow {
        emit(current())
        emitAll(fetched.filterNotNull())
    }.distinctUntilChanged()

    private suspend fun fetch() {
        withTimeoutOrNull(FETCH_TIMEOUT) { remote.fetchAndActivate() }
    }

    private suspend fun readActive(noMonetization: Boolean? = null): AppConfig {
        var active = AppConfig.from(remote.active())
        if (isDebug) {
            val pick = picked ?: Picked(dataStore.data.first()[NetworkKey]).also { picked = it }
            // The extra of this start wins, for the two slots it is about.
            val atStart = onlyNetwork ?: pick.network
            active = active.copy(
                adSplash = active.adSplash.only(atStart, DefaultSplashSlot),
                adRewardFreeze = active.adRewardFreeze.only(atStart, DefaultRewardFreezeSlot),
                adInterNav = active.adInterNav.only(pick.network, DefaultInterNavSlot),
                adAppOpenResume = active.adAppOpenResume.only(pick.network, DefaultAppOpenResumeSlot),
                adNativeOnboarding = active.adNativeOnboarding.only(pick.network, DefaultNativeOnboardingSlot),
                adNativeSplash = active.adNativeSplash.only(pick.network, DefaultNativeSplashSlot),
            )
        }
        return if (isMonetizationOff(noMonetization)) active.copy(adsEnabled = false, paywallEnabled = false) else active
    }
}
