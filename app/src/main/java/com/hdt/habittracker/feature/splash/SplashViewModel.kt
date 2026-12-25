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
import com.hdt.habittracker.domain.OnboardingRepository
import kotlin.time.TimeSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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

    private val configLoad = viewModelScope.async {
        config.load(noMonetization)
        AdLog.step("config")
        config.current().also { barMillis = it.barMillis() }
    }

    private val isAdReady = viewModelScope.async {
        val loaded = configLoad.await()
        isNewStart && ads.prepareAppOpen(loaded, start, isOnline)
    }

    private val isResumed = MutableStateFlow(true)
    private var wasAwayWithAdReady = false
    private var adJob: Job? = null

    init {
        viewModelScope.launch {
            if (isAdReady.await()) {
                isResumed.first { !it }
                wasAwayWithAdReady = true
            }
        }
    }

    /** About the activity of the splash. Turning the phone does not count as a pause. */
    fun onResumedChange(resumed: Boolean) {
        isResumed.value = resumed
    }

    /** Returns when the ad is gone or there is none. Shows it once, also when called again. */
    suspend fun showAd(activity: Activity) {
        if (!isAdReady.await()) return
        val job = adJob ?: viewModelScope.launch {
            if (wasAwayWithAdReady || !isResumed.value) {
                ads.skipAppOpen(AdSkipReason.BACKGROUND)
            } else {
                ads.showAppOpen(activity, isResumed, start)
            }
        }.also { adJob = it }
        job.join()
    }

    /** The next screen is open. */
    fun onLeft() {
        AdLog.step("next screen")
        viewModelScope.launch {
            val loaded = configLoad.await()
            if (isOnline) ads.preloadReward(loaded)
        }
    }

    private fun AppConfig.barMillis() = if (isOnline) adSplash.totalTimeoutMs else splashMinMs
}
