package com.hdt.habittracker.feature.splash

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.core.ads.AdConsent
import com.hdt.habittracker.core.ads.AdLog
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.NativeSlot
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.NativeLayout
import com.hdt.habittracker.core.network.InternetGate
import com.hdt.habittracker.core.network.NetworkStatus
import com.hdt.habittracker.domain.AdSkipReason
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.connectWithin
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * [noMonetization] comes from the intent, see [ConfigRepository.load]. [isNewStart] is false when
 * Android brings back an activity that it had removed, which is no reason for an ad.
 */
class SplashViewModel(
    noMonetization: Boolean?,
    isNewStart: Boolean,
    private val onboarding: OnboardingRepository,
    config: ConfigRepository,
    private val ads: AdManager,
    timeSource: TimeSource,
    network: NetworkStatus,
    private val billing: BillingRepository? = null,
    /** Null in tests that do not look at the network dialog. */
    private val gate: InternetGate? = null,
    /** Null in tests that do not look at consent: ads are allowed then. */
    private val consent: AdConsent? = null,
) : ViewModel() {

    private val start = SplashTime(timeSource).also {
        AdLog.splashStart = timeSource.markNow()
        AdLog.step("splash")
    }

    private val isFormVisible = MutableStateFlow(false)

    init {
        gate?.start(noMonetization)
        viewModelScope.launch {
            combine(isFormVisible, gate?.isBlocked ?: flowOf(false)) { form, blocked ->
                form || blocked == true
            }.collect(start::setPaused)
        }
    }

    /** True while the time of the splash stands still. */
    val isPaused: Boolean get() = start.isPaused

    /** Null while loading. */
    val isOnboardingDone: StateFlow<Boolean?> = onboarding.isDone
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** With a network the splash has no minimum time. Read again when the app was blocked. */
    var isOnline = network.isOnline()
        private set

    private val network = network
    private val noMonetization = noMonetization
    private val isNewStart = isNewStart
    private val config = config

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
            announceAd(it)
        }
    }

    /** The native ad of the splash. */
    val nativeAd: StateFlow<NativeSlot> = ads.splashNativeAd
    val nativeLayout: StateFlow<NativeLayout> = ads.splashNativeLayout

    /** The line about the ad and the place of the native ad come together. */
    private suspend fun announceAd(stored: AppConfig) {
        _mayShowAd.value = isNewStart && ads.mayShowAppOpen(stored, isOnline)
        if (!_mayShowAd.value) return ads.closeSplashNative()
        if (isConsentRefused) return ads.closeSplashNative()
        ads.holdSplashNative(stored)
        if (nativeAd.value != NativeSlot.Loading) return
        viewModelScope.launch {
            // The one of the onboarding starts when this one has a result, to be there in time.
            nativeAd.first { it != NativeSlot.Loading }
            if (!onboarding.isDone.first() && isOnline && isConsentGiven()) {
                ads.loadNative(configLoad.await())
            }
        }
    }

    /** A new one after every time without a network. */
    private var configLoad = newConfigLoad()

    private fun newConfigLoad() = viewModelScope.async(start = CoroutineStart.LAZY) {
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
        storedConfig.await()
        configLoad.start()
        // No ad was allowed yet: the SDKs wait for the answer of this start.
        if (consent != null && !consent.wasAllowed()) {
            val isGiven = consentInTime()
            if (isGiven != true) {
                ads.skipAppOpen(if (isGiven == null) AdSkipReason.TIMEOUT else AdSkipReason.CONSENT)
                return@async false
            }
        }
        prepareAd()
    }

    /** Null when `total_timeout_ms` is over first. That clock stands still while a form is open. */
    private suspend fun consentInTime(): Boolean? {
        val result = consentResult ?: return true
        val total = storedConfig.await().adSplash.totalTimeoutMs.milliseconds
        while (true) {
            val left = total - start.elapsedNow()
            if (result.isCompleted || !left.isPositive()) break
            withTimeoutOrNull(left.coerceAtLeast(10.milliseconds)) { result.join() }
        }
        return if (result.isCompleted) result.await() else null
    }

    private var awayWatch: Job? = null

    private fun watchForAway() {
        if (awayWatch != null) return
        awayWatch = viewModelScope.launch {
            isResumed.first { !it }
            wasAwayWithAdReady = true
        }
    }

    /** Stops when the app is blocked, and begins again with a new config when the network is back. */
    private suspend fun prepareAd(): Boolean {
        awaitNetwork()
        var stored = storedConfig.await()
        var isAgain = false
        while (true) {
            configLoad.start()
            // Null when the app gets blocked first.
            val isReady = merge<Boolean?>(
                flow {
                    emit(ads.prepareAppOpen(stored, start, isOnline, configLoad, isAgain, ::watchForAway))
                },
                (gate?.isBlocked ?: flowOf(false)).filter { it == true }.map { null },
            ).first()
            if (isReady != null) return isReady
            awaitNetwork()
            stored = config.stored(noMonetization)
            isAgain = true
        }
    }

    /** The newest activity of the splash. Null after it, so that no old one is kept. */
    private val screen = MutableStateFlow<Activity?>(null)

    /** False once the ad or the next screen opens: the form must not come up over them. */
    private var mayShowForm = true

    /** False when this start may not have ads. Null before [showAd]. */
    private var consentResult: Deferred<Boolean>? = null

    private var isConsentRefused = false

    private suspend fun isConsentGiven() = consentResult?.await() != false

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
        screen.value = activity
        awaitNetwork()
        if (consentResult == null) {
            // The answer of an earlier start in this process does not count for this one.
            ads.hasConsent = null
            consentResult = viewModelScope.async {
                // no_monetization skips the whole step.
                val isGiven = consent == null || config.isMonetizationOff(noMonetization) ||
                    consent.gather(screen, { mayShowForm }) { isFormVisible.value = it }
                ads.hasConsent = isGiven
                isConsentRefused = !isGiven
                // Here and not where the ad is announced, which can be before this has started.
                if (!isGiven) ads.closeSplashNative()
                isGiven
            }
        }
        storeConnection.start()
        val isReady = isAdReady.await()
        // The form and the dialog must not be left behind on the next screen. An ad that is ready
        // does not wait for an update that shows nothing.
        if (!isReady) consentInTime()
        do {
            if (isFormVisible.value) consentResult?.await()
            gate?.awaitOpen()
            // The form can have come up behind the dialog.
        } while (isFormVisible.value)
        mayShowForm = false
        if (!isReady) return
        if (adJob == null) {
            adJob = viewModelScope.launch {
                val opened = launch {
                    ads.isAdOpen.first { it }
                    canLeave.complete(Unit)
                }
                val result = consentResult
                if (result != null && result.isCompleted && !result.await()) {
                    ads.skipAppOpen(AdSkipReason.CONSENT)
                } else if (wasAwayWithAdReady || !isResumed.value || ads.isSplashNativeClicked) {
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
        screen.value = null
        val isOnboarding = isOnboardingDone.value == false
        viewModelScope.launch {
            val loaded = configLoad.await()
            ads.closeSplashNative()
            if (!isOnline || !isConsentGiven()) return@launch
            // Mostly loading since the splash. This is for a splash that had no native ad.
            if (isOnboarding) ads.loadNative(loaded)
            ads.isAdOpen.first { !it }
            ads.preloadReward(loaded)
            ads.preloadBetweenScreens(loaded)
        }
    }

    /** After turning the phone, [showAd] can wait next to [prepareAd]. */
    private val networkWait = Mutex()

    /** Nothing of the start goes on while the app is blocked. */
    private suspend fun awaitNetwork() = networkWait.withLock {
        val gate = gate ?: return
        val wasBlocked = gate.isBlocked.filterNotNull().first()
        if (!wasBlocked) return
        gate.awaitOpen()
        // What was asked without a network is of no use now.
        config.dropEarlyFetch()
        configLoad = newConfigLoad()
        val wasOnline = isOnline
        isOnline = network.isOnline()
        // Otherwise the notice about the ad could change in the middle of the splash.
        if (isOnline == wasOnline) return
        val stored = storedConfig.await()
        barMillis = stored.barMillis()
        announceAd(stored)
    }

    private fun AppConfig.barMillis() = if (isOnline) adSplash.totalTimeoutMs else splashMinMs
}
