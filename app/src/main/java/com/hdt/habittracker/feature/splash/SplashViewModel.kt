package com.hdt.habittracker.feature.splash

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.core.ads.AdLog
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.network.NetworkStatus
import com.hdt.habittracker.domain.AdSkipReason
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.connectWithin
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * [noMonetization] comes from the intent, see [ConfigRepository.load]. [isNewStart] is false when
 * Android brings back an activity that it had removed, which is no reason for an ad.
 */
class SplashViewModel(
    noMonetization: Boolean?,
    isNewStart: Boolean,
    onboarding: OnboardingRepository,
    config: ConfigRepository,
    private val ads: AdManager,
    timeSource: TimeSource,
    network: NetworkStatus,
    private val billing: BillingRepository? = null,
) : ViewModel() {

    private val start = timeSource.markNow().also {
        AdLog.splashStart = it
        AdLog.step("splash")
    }

    /** Null while loading. */
    val isOnboardingDone: StateFlow<Boolean?> = onboarding.isDone
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** With a network the splash has no minimum time. */
    val isOnline = network.isOnline()

    /** The time in which the loading bar fills. Comes from the default until the config is here. */
    var barMillis = AppConfig().barMillis()
        private set

    private val _mayShowAd = MutableStateFlow(false)

    /** By the config of the last start of the app. The new one does not change it. */
    val mayShowAd: StateFlow<Boolean> = _mayShowAd.asStateFlow()

    // All lazy: nothing of this starts before [showAd], which comes after the first frame.

    /** By the last start of the app. */
    private val storedConfig = viewModelScope.async(start = CoroutineStart.LAZY) {
        config.stored(noMonetization).also {
            barMillis = it.barMillis()
            _mayShowAd.value = isNewStart && ads.mayShowAppOpen(it, isOnline)
        }
    }

    private val configLoad = viewModelScope.async(start = CoroutineStart.LAZY) {
        // Before the load, which replaces the stored config.
        storedConfig.await()
        config.load(noMonetization)
        AdLog.step("config")
        config.current().also { barMillis = it.barMillis() }
    }

    /** Once, next to the ads: the splash does not wait for the store. */
    private val storeConnection = viewModelScope.launch(start = CoroutineStart.LAZY) {
        billing?.connectWithin(storedConfig.await().products)
    }

    private val isResumed = MutableStateFlow(true)
    private var wasAwayWithAdReady = false

    private val isAdReady = viewModelScope.async(start = CoroutineStart.LAZY) {
        if (!isNewStart) {
            configLoad.await()
            return@async false
        }
        val stored = storedConfig.await()
        configLoad.start()
        ads.prepareAppOpen(stored, start, isOnline, configLoad).also { isReady ->
            if (isReady) {
                viewModelScope.launch {
                    isResumed.first { !it }
                    wasAwayWithAdReady = true
                }
            }
        }
    }

    private var adJob: Job? = null
    private val canLeave = CompletableDeferred<Unit>()

    /** About the activity of the splash. Turning the phone does not count as a pause. */
    fun onResumedChange(resumed: Boolean) {
        isResumed.value = resumed
    }

    /**
     * Returns when the next screen can open: the ad is on the screen or there is none. Shows it
     * once, also when called again.
     */
    suspend fun showAd(activity: Activity) {
        storeConnection.start()
        if (!isAdReady.await()) return
        if (adJob == null) {
            adJob = viewModelScope.launch {
                val opened = launch {
                    ads.isAdOpen.first { it }
                    canLeave.complete(Unit)
                }
                if (wasAwayWithAdReady || !isResumed.value) {
                    ads.skipAppOpen(AdSkipReason.BACKGROUND)
                } else {
                    ads.showAppOpen(activity, isResumed, start)
                }
                opened.cancel()
                canLeave.complete(Unit)
            }
        }
        canLeave.await()
    }

    /** The next screen is open, maybe behind the ad. */
    fun onLeft() {
        AdLog.step("next screen")
        viewModelScope.launch {
            val loaded = configLoad.await()
            ads.isAdOpen.first { !it }
            if (isOnline) ads.preloadReward(loaded)
        }
    }

    private fun AppConfig.barMillis() = if (isOnline) adSplash.totalTimeoutMs else splashMinMs
}
