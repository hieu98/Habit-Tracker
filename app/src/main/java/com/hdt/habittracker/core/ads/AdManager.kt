package com.hdt.habittracker.core.ads

import android.app.Activity
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.hdt.habittracker.core.config.AdSlot
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.core.config.NativeLayout
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.AdPlacement
import com.hdt.habittracker.domain.AdSkipReason
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.PlusStatus
import java.time.Clock
import java.util.Currency
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val READY_CHECK_INTERVAL = 100.milliseconds

/** How long an ad from the stored config waits for the new config. */
private val NEW_CONFIG_WAIT = 300.milliseconds

/** An ad that is on the screen pauses the activity below it much sooner. */
private val LOST_AD_TIMEOUT = 3.seconds

/** An ad that was closed this shortly ago counts as still open for the return to the app. */
private val JUST_CLOSED = 1.seconds

private val StartsKey = intPreferencesKey("app_starts")
private val LastInterstitialKey = longPreferencesKey("last_interstitial_at")

sealed interface NativeSlot {
    data object Hidden : NativeSlot
    data object Loading : NativeSlot
    data class Ready(val content: NativeContent) : NativeSlot
}

/** One step of a slot, for the test tools. */
data class AdStepInfo(
    /** The Remote Config key. */
    val slot: String,
    val network: AdNetworkId,
    val format: AdFormat,
    val adUnit: String,
    val state: AdStepState,
)

sealed interface AdStepState {
    data object NotRequested : AdStepState
    data object Loading : AdStepState
    data object Ready : AdStepState
    data class Error(val message: String) : AdStepState
}

/** Follows the steps of a slot, keeps the limits and logs. [scope] has to live as long as the process. */
class AdManager(
    private val networks: List<AdNetwork>,
    private val dataStore: DataStore<Preferences>,
    private val analytics: Analytics,
    private val clock: Clock,
    private val scope: CoroutineScope,
    /** Null for a user who is never Plus, in tests. */
    private val billing: BillingRepository? = null,
    /** The stored answer about consent. Counts while [hasConsent] is null. */
    private val wasAllowed: suspend () -> Boolean = { true },
) {
    private class Step(val network: AdNetwork, val ad: AdSource, val timeout: Duration)

    /** False for an SDK that does not start. That must not take the app down. */
    private val sdkStarts = ConcurrentHashMap<AdNetworkId, Deferred<Boolean>>()

    /** By preload id. A preloader must be started only once. */
    private val preloads = ConcurrentHashMap<String, Deferred<Boolean>>()

    /** The step of each key in [preloads]. */
    private val preloadSteps = ConcurrentHashMap<String, Step>()

    /** By the name in [succeeds], why it did not work. */
    private val failures = ConcurrentHashMap<String, String>()

    /** Starts with the first SDK, as there is no ad to drop before that. */
    private val plusWatch by lazy {
        scope.launch { billing?.plusStatus?.collect { if (it is PlusStatus.Active) dropAll() } }
    }

    /** The splash steps by the newest config of this start. */
    private val splashSteps = MutableStateFlow(emptyList<Step>())

    /** Preload ids of the splash steps that this start has asked for. */
    private var splashBegun: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private var splashTotal = Duration.ZERO

    private val openAd = MutableStateFlow(false)

    /** True while a full screen ad covers the app. What the user has to see waits until it is false. */
    val isAdOpen: StateFlow<Boolean> = openAd.asStateFlow()

    /**
     * The answer about consent of this start, from the splash. When it is false no SDK may start
     * after the splash. The splash itself asks before [prepareAppOpen]. Null when no splash ran in
     * this process: the system had killed it and the app opened the old screen.
     */
    @Volatile
    var hasConsent: Boolean? = null
        set(value) {
            field = value
            if (value == false) dropAll()
        }

    private suspend fun mayLoad() = hasConsent ?: wasAllowed()

    /** True from the request for an ad between screens until it is closed. */
    private val isShowingBetween = AtomicBoolean()

    private var isAway = false
    private var wasAdOpenWhenLeft = false
    private var skipNextReturn = false
    private var adClosedAt: Long? = null

    private val native = MutableStateFlow<NativeSlot>(NativeSlot.Hidden)

    /** The native ad at the bottom of the onboarding. */
    val nativeAd: StateFlow<NativeSlot> = native.asStateFlow()

    private val onboardingLayout = MutableStateFlow(NativeLayout.MEDIUM_MEDIA_LEFT)
    val nativeLayout: StateFlow<NativeLayout> = onboardingLayout.asStateFlow()

    private var nativeJob: Job? = null

    private val splashNative = MutableStateFlow<NativeSlot>(NativeSlot.Hidden)

    /** The native ad at the bottom of the splash. */
    val splashNativeAd: StateFlow<NativeSlot> = splashNative.asStateFlow()

    private val splashLayout = MutableStateFlow(NativeLayout.MEDIUM_MEDIA_TOP)
    val splashNativeLayout: StateFlow<NativeLayout> = splashLayout.asStateFlow()

    private var splashNativeJob: Job? = null
    private var splashNativeSteps = emptyList<Step>()

    /** Time of the splash at which its native ad came onto the screen. */
    private var splashNativeSince: Duration? = null

    private val splashNativeClick = MutableStateFlow(false)

    /** The user has left through the native ad of the splash: no interstitial in this start. */
    val isSplashNativeClicked: Boolean get() = splashNativeClick.value

    /** Every step of every slot that is on in [config]. Loads nothing. */
    suspend fun stepStates(config: AppConfig): List<AdStepInfo> = listOf(
        "ad_splash" to config.splashSteps(),
        "ad_reward_freeze" to config.rewardSteps(),
        "ad_inter_nav" to config.navSteps(),
        "ad_app_open_resume" to config.resumeSteps(),
        "ad_native_onboarding" to config.nativeSteps(),
        "ad_native_splash" to config.splashNativeSteps(),
    ).flatMap { (slot, steps) ->
        steps.map { AdStepInfo(slot, it.network.name, it.ad.format, it.ad.adUnit, stateOf(it)) }
    }

    private suspend fun stateOf(step: Step): AdStepState {
        if (step.hasAd()) return AdStepState.Ready
        step.network.loadError(step.ad)?.let { return AdStepState.Error(it) }
        val preload = preloads[step.ad.preloadId] ?: return AdStepState.NotRequested
        if (!preload.isCompleted || preload.await()) return AdStepState.Loading
        val reason = failures["${step.ad.preloadId} preload"] ?: failures["${step.network.name} initialize"]
        return AdStepState.Error(reason ?: "not started")
    }

    /** Starts the SDKs that [config] needs, but not the late ones, and loads nothing yet. */
    private fun initialize(config: AppConfig) {
        (config.splashSteps() + config.rewardSteps())
            .filterNot { it.network.startsLate }
            .forEach { startSdk(it.network).start() }
    }

    /**
     * Call it after the splash: a video would take the network and the main thread from its ad.
     * One step at a time, like the splash, and no more after the first video.
     */
    fun preloadReward(config: AppConfig) = scope.launch {
        if (!isPlus()) loadFirst(config.rewardSteps())
    }

    /** False when ads or the video are turned off. */
    fun offersReward(config: AppConfig) = config.rewardSteps().isNotEmpty()

    /**
     * Returns when a video is ready, which can be never: the caller limits the wait. Loads nothing
     * for Plus, who needs no video.
     */
    suspend fun awaitReward(config: AppConfig) {
        if (isPlus()) awaitCancellation()
        sdkStarts.dropFailed()
        preloads.dropFailed()
        val steps = config.rewardSteps()
        // In the scope of the process: the end of the wait does not stop a load.
        scope.launch { loadFirst(steps) }
        while (steps.none { it.hasAd() }) delay(READY_CHECK_INTERVAL)
    }

    /**
     * Returns when the video is closed, true when it was on the screen. [onReward] runs at most once,
     * as soon as the SDK reports the reward.
     */
    suspend fun showReward(
        activity: Activity,
        isResumed: StateFlow<Boolean>,
        config: AppConfig,
        onReward: suspend () -> Unit,
    ): Boolean {
        val steps = config.rewardSteps()
        val asked = TimeSource.Monotonic.markNow()
        val isRewarded = AtomicBoolean()
        val reward = { if (isRewarded.compareAndSet(false, true)) scope.launch { onReward() } }
        try {
            for (step in steps) {
                if (!step.hasAd()) continue
                val listener = FullScreenListener(AdPlacement.FREEZE, step, asked) { reward() }
                val result = step.showWatched(activity, isResumed, listener)
                if (result is AdResult.Shown) {
                    listener.onShown()
                    if (result.rewarded) listener.onRewarded()
                }
                if (listener.isShown) {
                    adClosedAt = clock.millis()
                    return true
                }
                if (result == null) break
            }
            skip(AdPlacement.FREEZE, AdSkipReason.ERROR)
            return false
        } finally {
            openAd.value = false
            scope.launch { if (!isPlus()) loadFirst(steps) }
        }
    }

    /** What is needed from Home on: the interstitial between screens and the app open ad. */
    suspend fun preloadBetweenScreens(config: AppConfig) {
        if (isPlus()) return
        loadFirst(config.navSteps())
        loadFirst(config.resumeSteps())
    }

    /**
     * For the test tools. Returns when an interstitial between screens is ready, or when no step
     * has one. The caller limits the wait.
     */
    suspend fun awaitInterstitial(config: AppConfig) {
        if (isPlus()) return
        sdkStarts.dropFailed()
        preloads.dropFailed()
        val steps = config.navSteps()
        // In the scope of the process: the end of the wait does not stop a load.
        val load = scope.launch { loadFirst(steps) }
        while (load.isActive && steps.none { it.hasAd() }) delay(READY_CHECK_INTERVAL)
    }

    private suspend fun loadFirst(steps: List<Step>) {
        if (!mayLoad()) return
        for (step in steps) {
            step.network.retry(step.ad)
            // Null while the SDK is still starting. The preload goes on then.
            val started = withTimeoutOrNull(step.timeout) { preload(step) }
            if (started == true) awaitLoad(step, step.timeout)
            if (step.hasAd()) break
        }
    }

    /**
     * Call it on every change of screen from Home on, on the main thread. Never waits for an ad.
     * [isAdOpen] is true at once, so that the new screen does not start what the user has to see.
     * Returns true when an ad was on the screen.
     */
    suspend fun showBetweenScreens(
        activity: Activity,
        isResumed: StateFlow<Boolean>,
        config: suspend () -> AppConfig,
    ): Boolean = showBetween(AdPlacement.NAV, activity, isResumed, config)

    /** The app went to the background. */
    fun onBackground() {
        isAway = true
        wasAdOpenWhenLeft = openAd.value
    }

    /** The app itself, or an ad, has opened a screen of another app. */
    fun onOtherScreenOpened() {
        skipNextReturn = true
    }

    /** The activity is in front again. What did not send the app to the background is over. */
    fun onActivityResumed() {
        skipNextReturn = false
    }

    /**
     * Call it when the app comes to the front. Does nothing when it was not away. [isInApp] is true
     * from Home on, [isCovered] while a paywall or a dialog lies above the screen.
     */
    suspend fun onForeground(
        activity: Activity,
        isResumed: StateFlow<Boolean>,
        isInApp: Boolean,
        isCovered: Boolean,
        config: suspend () -> AppConfig,
    ) {
        if (!isAway) return
        isAway = false
        val isSkipped = skipNextReturn
        skipNextReturn = false
        val closedAgo = adClosedAt?.let { (clock.millis() - it).milliseconds }
        val isJustClosed = closedAgo != null && !closedAgo.isNegative() && closedAgo < JUST_CLOSED
        if (isSkipped || !isInApp || isCovered || wasAdOpenWhenLeft || isJustClosed) return
        showBetween(AdPlacement.RESUME, activity, isResumed, config)
    }

    /** [placement] is NAV or RESUME. Returns true when an ad was on the screen. */
    private suspend fun showBetween(
        placement: AdPlacement,
        activity: Activity,
        isResumed: StateFlow<Boolean>,
        config: suspend () -> AppConfig,
    ): Boolean {
        if (openAd.value || !isShowingBetween.compareAndSet(false, true)) return false
        openAd.value = true
        val isShown: Boolean
        val steps = try {
            val current = config()
            val isNav = placement == AdPlacement.NAV
            val slot = if (isNav) current.adInterNav else current.adAppOpenResume
            val steps = if (isNav) current.navSteps() else current.resumeSteps()
            isShown = showIfReady(placement, steps, slot.minGapMs.milliseconds, activity, isResumed)
            steps
        } finally {
            openAd.value = false
            isShowingBetween.set(false)
        }
        // The next one. Nothing to do for a preloader that does that by itself.
        scope.launch { if (!isPlus()) loadFirst(steps) }
        return isShown
    }

    private suspend fun showIfReady(
        placement: AdPlacement,
        steps: List<Step>,
        minGap: Duration,
        activity: Activity,
        isResumed: StateFlow<Boolean>,
    ): Boolean {
        val refused = when {
            isPlus() -> AdSkipReason.PLUS
            steps.isEmpty() -> AdSkipReason.DISABLED
            !mayLoad() -> AdSkipReason.CONSENT
            isTooSoon(dataStore.data.first()[LastInterstitialKey], minGap) -> AdSkipReason.CAP
            else -> null
        }
        if (refused != null) {
            // Most changes of screen are too soon, so that is not worth an event.
            if (refused != AdSkipReason.CAP || placement != AdPlacement.NAV) skip(placement, refused)
            return false
        }
        val asked = TimeSource.Monotonic.markNow()
        for (step in steps) {
            if (!step.hasAd()) continue
            val listener = FullScreenListener(placement, step, asked)
            val result = step.showWatched(activity, isResumed, listener)
            if (result is AdResult.Shown) listener.onShown()
            if (listener.isShown) {
                adClosedAt = clock.millis()
                return true
            }
            if (result == null) break
        }
        skip(placement, AdSkipReason.ERROR)
        return false
    }

    /** Loads one native ad for the whole onboarding. [nativeAd] is loading at once. */
    fun loadNative(config: AppConfig) {
        val steps = config.nativeSteps()
        // One try for one onboarding: it starts during the splash and is asked for again after it.
        if (steps.isEmpty() || nativeJob != null) return
        onboardingLayout.value = config.adNativeOnboarding.layout
        native.value = NativeSlot.Loading
        nativeJob = scope.launch {
            var content: NativeContent? = null
            if (!isPlus()) {
                withTimeoutOrNull(steps.first().timeout) {
                    content = firstNative(steps) { NativeListener(AdPlacement.ONBOARDING, it) }
                }
            }
            native.value = content?.let { NativeSlot.Ready(it) } ?: NativeSlot.Hidden
        }
    }

    /** The onboarding is over. */
    fun closeNative(config: AppConfig) {
        nativeJob?.cancel()
        nativeJob = null
        close(native, config.nativeSteps())
    }

    /** Keeps the place of the native ad of the splash, before it can be loaded. */
    fun holdSplashNative(config: AppConfig) {
        if (config.splashNativeSteps().isEmpty()) return closeSplashNative()
        splashNativeJob?.cancel()
        splashNativeJob = null
        // Left by a splash that the user closed. The preload stays, as this start takes from it.
        (splashNative.value as? NativeSlot.Ready)?.content?.destroy()
        splashLayout.value = config.adNativeSplash.layout
        splashNative.value = NativeSlot.Loading
    }

    private fun loadSplashNative(steps: List<Step>, splashStart: TimeMark) {
        if (splashNativeJob?.isActive == true || splashNative.value is NativeSlot.Ready) return
        splashNativeSteps = steps
        splashNativeSince = null
        splashNative.value = NativeSlot.Loading
        splashNativeJob = scope.launch {
            val content = firstNative(steps) { NativeListener(AdPlacement.SPLASH_NATIVE, it) }
            splashNativeSince = content?.let { splashStart.elapsedNow() }
            splashNative.value = content?.let { NativeSlot.Ready(it) } ?: NativeSlot.Hidden
        }
    }

    /** The splash is over, or this start gets no ad. */
    fun closeSplashNative() {
        splashNativeJob?.cancel()
        splashNativeJob = null
        close(splashNative, splashNativeSteps)
        splashNativeSteps = emptyList()
    }

    private suspend fun firstNative(steps: List<Step>, listener: (Step) -> AdListener): NativeContent? {
        for (step in steps) {
            // A preload that was not dropped since an earlier try can still have its old error. A
            // dropped one has none, as [AdNetwork.drop] forgets it.
            if (preloads.containsKey(step.ad.preloadId) && step.network.hasFailed(step.ad)) step.network.retry(step.ad)
            if (withTimeoutOrNull(step.timeout) { preload(step) } != true) continue
            awaitLoad(step, step.timeout)
            if (step.hasAd()) step.network.takeNative(step.ad, listener(step))?.let { return it }
        }
        return null
    }

    private fun close(slot: MutableStateFlow<NativeSlot>, steps: List<Step>) {
        (slot.value as? NativeSlot.Ready)?.content?.destroy()
        slot.value = NativeSlot.Hidden
        scope.launch {
            for (step in steps) {
                if (preloads.remove(step.ad.preloadId) != null) step.network.drop(step.ad)
            }
        }
    }

    /**
     * Once per start of the app. Returns true when an ad is ready, and false when there will be
     * none. Waits until `total_timeout_ms` after [splashStart] at most.
     *
     * Loads by [config], the one of the last start, and does not wait for [newConfig] with that.
     *
     * Can be cancelled when the network is lost. Call it with [isAgain] when it is back: what has
     * failed gets another chance, and the start is not counted twice.
     */
    suspend fun prepareAppOpen(
        config: AppConfig,
        splashStart: TimeMark,
        isOnline: Boolean = true,
        newConfig: Deferred<AppConfig> = CompletableDeferred(config),
        isAgain: Boolean = false,
        /** When the full screen ad is there, which can be before this returns. Can run many times. */
        onReady: () -> Unit = {},
    ): Boolean {
        val history = if (isAgain) {
            sdkStarts.dropFailed()
            preloads.dropFailed()
            dataStore.data.first()
        } else {
            dataStore.edit { it[StartsKey] = (it[StartsKey] ?: 0) + 1 }
        }
        val begun: MutableSet<String> = ConcurrentHashMap.newKeySet()
        val broken: MutableSet<String> = ConcurrentHashMap.newKeySet()
        val changes = Channel<Unit>(Channel.CONFLATED)
        splashBegun = begun
        if (!isAgain) {
            splashNativeClick.value = false
            // The onboarding ad that failed in an earlier start of this process gets a new try.
            if (nativeJob?.isCompleted == true && native.value == NativeSlot.Hidden) nativeJob = null
        }
        // No ad whatever a config says, so there is nothing to wait for.
        refusal()?.let {
            splashSteps.value = emptyList()
            closeSplashNative()
            skipAppOpen(it)
            return false
        }

        fun limit(by: AppConfig) = by.appOpenLimit(history[StartsKey] ?: 0, history, isOnline)

        fun use(by: AppConfig) {
            splashTotal = by.adSplash.totalTimeoutMs.milliseconds
            splashSteps.value = if (limit(by) == null) by.splashSteps() else emptyList()
            if (isOnline) initialize(by)
            // The answer about consent can have come before this.
            if (by.splashNativeSteps().isEmpty() || limit(by) != null || hasConsent == false) {
                closeSplashNative()
            }
        }

        use(config)
        // Only here: a new config can take the native ad away, but not bring one. Nothing jumps then.
        if (config.splashNativeSteps().isNotEmpty() && limit(config) == null && hasConsent != false) {
            splashLayout.value = config.adNativeSplash.layout
            loadSplashNative(config.splashNativeSteps(), splashStart)
        }
        newConfig.invokeOnCompletion { changes.trySend(Unit) }
        // In the scope of the process: leaving the splash does not stop a load.
        val loader = scope.launch {
            launch { merge(splashNative, splashNativeClick).collect { changes.trySend(Unit) } }
            loadInOrder(splashStart, begun, broken, changes)
        }
        var isNew = false
        var hasWaitedForNew = false
        var skipReason: AdSkipReason? = null
        var minShow = config.adNativeSplash.minShowMs.milliseconds
        try {
            while (true) {
                if (isSplashNativeClicked) {
                    skipReason = AdSkipReason.BACKGROUND
                    break
                }
                // The store or the user can have answered in the meantime.
                skipReason = refusal()
                if (skipReason != null) {
                    splashSteps.value = emptyList()
                    closeSplashNative()
                    break
                }
                if (!isNew && newConfig.isCompleted) {
                    isNew = true
                    val latest = newConfig.await()
                    minShow = latest.adNativeSplash.minShowMs.milliseconds
                    use(latest)
                }
                val steps = splashSteps.value
                val left = splashTotal - splashStart.elapsedNow()
                if (isNew && steps.isEmpty()) {
                    skipReason = limit(newConfig.await())
                    break
                }
                // The splash waits for both ads, on the same clock, and the new config counts until
                // the end of that: it can still turn off an ad that is there.
                val slot = splashNative.value
                var wait = minOf(READY_CHECK_INTERVAL, left)
                if (steps.any { it.ad.preloadId in begun && it.hasAd() }) {
                    if (!isNew && !hasWaitedForNew) {
                        hasWaitedForNew = true
                        withTimeoutOrNull(minOf(NEW_CONFIG_WAIT, left)) { newConfig.join() }
                        continue
                    }
                    onReady()
                    val since = splashNativeSince
                    if (slot is NativeSlot.Ready && since != null) {
                        wait = minOf(wait, minShow - (splashStart.elapsedNow() - since))
                    }
                    if (slot == NativeSlot.Hidden || !wait.isPositive()) break
                } else if (isNew && steps.all { it.hasNoChance(begun, broken) }) {
                    if (slot != NativeSlot.Loading || !left.isPositive()) {
                        skipReason = AdSkipReason.ERROR
                        break
                    }
                } else if (!left.isPositive()) {
                    skipReason = AdSkipReason.TIMEOUT
                    break
                }
                withTimeoutOrNull(wait) { changes.receive() }
            }
        } finally {
            loader.cancel()
            // A late ad is of no use, and its frame stays until the splash is left.
            splashNativeJob?.cancel()
        }
        if (skipReason != null) skipAppOpen(skipReason)
        return skipReason == null
    }

    /**
     * One step at a time, as two loads would slow each other down. The next one starts when this one
     * failed or its `timeout_ms` is over.
     */
    private suspend fun loadInOrder(
        splashStart: TimeMark,
        begun: MutableSet<String>,
        broken: MutableSet<String>,
        changes: Channel<Unit>,
    ) {
        while (true) {
            splashSteps.first { steps -> steps.any { it.ad.preloadId !in begun } }
            // No more loads once an ad is there. A new config can take it away again.
            if (splashSteps.value.any { it.ad.preloadId in begun && it.hasAd() }) {
                delay(READY_CHECK_INTERVAL)
                continue
            }
            if (splashStart.elapsedNow() >= splashTotal) return
            // Picked only now: the list can have changed during the waits above.
            val step = splashSteps.value.firstOrNull { it.ad.preloadId !in begun } ?: continue
            // Before the step counts as begun: an old error would end the splash.
            if (step.network.hasFailed(step.ad)) step.network.retry(step.ad)
            begun += step.ad.preloadId
            // Null while the SDK is still starting. The preload goes on then.
            val started = withTimeoutOrNull(step.timeout) { preload(step) }
            if (started == false) broken += step.ad.preloadId
            changes.trySend(Unit)
            if (started == true) awaitLoad(step, step.timeout) { step.isInSplash() }
        }
    }

    private fun Step.isInSplash() = splashSteps.value.any { it.ad.preloadId == ad.preloadId }

    /** Returns when the ad is there, failed, is no longer wanted or [limit] is over. */
    private suspend fun awaitLoad(step: Step, limit: Duration, isWanted: () -> Boolean = { true }) {
        withTimeoutOrNull(limit) {
            while (isWanted() && !step.hasAd() && !step.network.hasFailed(step.ad)) {
                delay(READY_CHECK_INTERVAL)
            }
        }
    }

    private fun Step.hasNoChance(begun: Set<String>, broken: Set<String>) =
        ad.preloadId in broken || (ad.preloadId in begun && network.hasFailed(ad))

    /** Whether this start of the app can have an ad by [config]. Ask before [prepareAppOpen] counts the start. */
    suspend fun mayShowAppOpen(config: AppConfig, isOnline: Boolean): Boolean {
        if (isPlus()) return false
        val history = dataStore.data.first()
        return config.appOpenLimit((history[StartsKey] ?: 0) + 1, history, isOnline) == null
    }

    /** Null when nothing speaks against an ad in the start with the number [start]. */
    private fun AppConfig.appOpenLimit(start: Int, history: Preferences, isOnline: Boolean) = when {
        splashSteps().isEmpty() -> AdSkipReason.DISABLED
        !isOnline -> AdSkipReason.OFFLINE
        start < adSplash.fromSession -> AdSkipReason.CAP
        isTooSoon(history[LastInterstitialKey], adSplash.minGapMs.milliseconds) -> AdSkipReason.CAP
        else -> null
    }

    /**
     * Returns when the ad is closed or there is none. The next screen can open earlier, as soon as
     * [isAdOpen] is true. [isResumed] is about the splash: when it stays resumed there is no ad on
     * the screen, whatever the SDK reports or forgets to report.
     */
    suspend fun showAppOpen(activity: Activity, isResumed: StateFlow<Boolean>, splashStart: TimeMark) = try {
        showFirstReady(activity, isResumed, splashStart)
    } finally {
        openAd.value = false
    }

    /**
     * Run it while the activity below the ads is resumed. Then no ad covers it, and the app must not
     * wait forever for an SDK that never reports the close.
     */
    suspend fun closeLostAd(): Nothing = openAd.collectLatest { isOpen ->
        if (!isOpen) return@collectLatest
        delay(LOST_AD_TIMEOUT)
        AdLog.step("the close was never reported")
        openAd.value = false
    }

    private suspend fun showFirstReady(
        activity: Activity,
        isResumed: StateFlow<Boolean>,
        splashStart: TimeMark,
    ) {
        // Bought after the ad was loaded.
        if (isPlus()) return skipAppOpen(AdSkipReason.PLUS)
        val left = splashSteps.value.toMutableList()
        while (left.isNotEmpty()) {
            val step = left.firstOrNull { it.ad.preloadId in splashBegun && it.hasAd() }
                ?: left.firstOrNull { it.ad.preloadId !in splashBegun }
                ?: break
            left -= step
            // After an ad that could not be shown, the next step may not be loaded yet.
            if (splashBegun.add(step.ad.preloadId)) {
                val time = minOf(step.timeout, splashTotal - splashStart.elapsedNow())
                var hasWaited = false
                withTimeoutOrNull(time) {
                    if (!preload(step)) return@withTimeoutOrNull
                    hasWaited = !step.hasAd()
                    awaitLoad(step, time) { step.isInSplash() }
                }
                if (hasWaited && !isResumed.value) return skipAppOpen(AdSkipReason.BACKGROUND)
            }
            if (!step.hasAd()) continue
            val listener = FullScreenListener(AdPlacement.APP_OPEN, step, splashStart)
            val result = step.showWatched(activity, isResumed, listener)
            if (result is AdResult.Shown) listener.onShown()
            if (listener.isShown) {
                adClosedAt = clock.millis()
                return
            }
            // A lost ad can still turn up, so no second one on top of it.
            if (result == null) break
        }
        skipAppOpen(AdSkipReason.ERROR)
    }

    /** Null when the ad got lost: [isResumed] stayed true, so there is nothing on the screen. */
    private suspend fun Step.showWatched(
        activity: Activity,
        isResumed: StateFlow<Boolean>,
        listener: FullScreenListener,
    ): AdResult? {
        AdLog.step("${ad.preloadId} show")
        val result = channelFlow {
            launch { send(showOrFail(activity, listener)) }
            isResumed.collectLatest { resumed ->
                if (resumed) {
                    delay(LOST_AD_TIMEOUT)
                    send(null)
                }
            }
        }.first()
        listener.isOver.set(true)
        AdLog.result(network.name, ad.format, "show ended: ${result ?: "the ad got lost"}")
        return result
    }

    private inner class FullScreenListener(
        private val placement: AdPlacement,
        private val step: Step,
        private val since: TimeMark,
        private val reward: () -> Unit = {},
    ) : AdListener {
        override fun onRewarded() = reward()

        private val shown = AtomicBoolean()
        val isShown get() = shown.get()
        val isOver = AtomicBoolean()

        override fun onShown() {
            if (!shown.compareAndSet(false, true)) return
            if (!isOver.get()) openAd.value = true
            AdLog.step("${step.ad.preloadId} is on the screen")
            val waitMs = since.elapsedNow().inWholeMilliseconds
            analytics.log(AnalyticsEvent.AdShow(placement, step.ad.format, step.network.name, waitMs))
            val now = clock.millis()
            scope.launch { dataStore.edit { it[LastInterstitialKey] = now } }
        }

        override fun onRevenue(value: Double, currency: Currency) =
            analytics.log(AnalyticsEvent.AdRevenue(placement, step.network.name, value, currency))

        override fun onClicked() = onOtherScreenOpened()
    }

    private inner class NativeListener(
        private val placement: AdPlacement,
        private val step: Step,
    ) : AdListener {
        private val since = TimeSource.Monotonic.markNow()
        private val shown = AtomicBoolean()

        override fun onShown() {
            if (!shown.compareAndSet(false, true)) return
            val waitMs = since.elapsedNow().inWholeMilliseconds
            val format = step.ad.format
            analytics.log(AnalyticsEvent.AdShow(placement, format, step.network.name, waitMs))
        }

        override fun onRevenue(value: Double, currency: Currency) = analytics.log(
            AnalyticsEvent.AdRevenue(placement, step.network.name, value, currency),
        )

        override fun onClicked() {
            if (placement == AdPlacement.SPLASH_NATIVE) splashNativeClick.value = true
            onOtherScreenOpened()
        }
    }

    private suspend fun isPlus() = billing?.plusStatus?.first() is PlusStatus.Active

    /** Why this user may not get any ad now, or null. */
    private suspend fun refusal() = when {
        isPlus() -> AdSkipReason.PLUS
        hasConsent == false -> AdSkipReason.CONSENT
        else -> null
    }

    /** Throws away every ad that is held or on its way. An ad on the screen stays. */
    private fun dropAll() {
        nativeJob?.cancel()
        // Not destroyed here: its view belongs to the main thread.
        native.value = NativeSlot.Hidden
        for ((id, preload) in preloads) {
            val step = preloadSteps[id] ?: continue
            scope.launch {
                preload.await()
                succeeds("$id drop") { step.network.drop(step.ad) }
                preloads.remove(id, preload)
            }
        }
    }

    fun skipAppOpen(reason: AdSkipReason) = skip(AdPlacement.APP_OPEN, reason)

    private fun skip(placement: AdPlacement, reason: AdSkipReason) {
        AdLog.step("no ad ($placement): $reason")
        analytics.log(AnalyticsEvent.AdSkip(placement, reason))
    }

    private fun AppConfig.splashSteps() = steps("splash", adSplash)

    private fun AppConfig.rewardSteps() = steps("reward_freeze", adRewardFreeze)

    private fun AppConfig.navSteps() = steps("inter_nav", adInterNav)

    private fun AppConfig.resumeSteps() = steps("app_open_resume", adAppOpenResume)

    private fun AppConfig.nativeSteps() = steps("native_onboarding", adNativeOnboarding)

    private fun AppConfig.splashNativeSteps() = steps("native_splash", adNativeSplash)

    /** Without the steps of a network that is not in the app. */
    private fun AppConfig.steps(slotName: String, slot: AdSlot): List<Step> {
        if (!adsEnabled || !slot.isEnabled) return emptyList()
        val counts = mutableMapOf<String, Int>()
        return slot.steps.mapNotNull { step ->
            val network = networks.find { it.name == step.network } ?: return@mapNotNull null
            // Not by the place in the list: a step that only moved must not load again.
            val key = "$slotName-${step.network}-${step.format}-${step.adUnit}"
            val preloadId = "$key-${counts.merge(key, 1, Int::plus)}"
            Step(network, AdSource(preloadId, step.format, step.adUnit), step.timeoutMs.milliseconds)
        }
    }

    private fun startSdk(network: AdNetwork): Deferred<Boolean> =
        sdkStarts.computeIfAbsent(network.name) {
            scope.async(start = CoroutineStart.LAZY) {
                succeeds("${network.name} initialize") { network.initialize() }
            }
        }

    /** Returns when the ad is loading, or false when the SDK is broken or the user may not get ads. */
    private suspend fun preload(step: Step): Boolean {
        val id = step.ad.preloadId
        plusWatch.start()
        preloadSteps[id] = step
        return preloads.computeIfAbsent(id) {
            scope.async(start = CoroutineStart.LAZY) {
                // Asked again after the SDK, which takes seconds to start.
                if (refusal() != null || !startSdk(step.network).await() || refusal() != null) {
                    // A refusal is no error of the step: it can load once ads are allowed again.
                    if (refusal() != null) preloads.remove(id)
                    return@async false
                }
                succeeds("$id preload") { step.network.preload(step.ad) }
            }
        }.await()
    }

    private suspend fun <K : Any> ConcurrentHashMap<K, Deferred<Boolean>>.dropFailed() {
        for ((key, result) in this) if (result.isCompleted && !result.await()) remove(key, result)
    }

    private suspend fun succeeds(name: String, block: suspend () -> Unit): Boolean = try {
        AdLog.step("$name starts")
        block()
        AdLog.step("$name is done")
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AdLog.step("$name failed: $e")
        failures[name] = e.toString()
        false
    }

    private fun isTooSoon(lastAt: Long?, minGap: Duration): Boolean {
        if (lastAt == null) return false
        // Negative after the user turned the clock back.
        val gap = (clock.millis() - lastAt).milliseconds
        return !gap.isNegative() && gap < minGap
    }

    /** An SDK can throw when it is asked before its start is done. That means no ad yet. */
    private suspend fun Step.hasAd(): Boolean = try {
        network.isReady(ad)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AdLog.step("${ad.preloadId} is not ready: $e")
        false
    }

    private suspend fun Step.showOrFail(activity: Activity, listener: AdListener): AdResult = try {
        network.show(activity, ad, listener)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AdResult.Failed(e.toString())
    }
}
