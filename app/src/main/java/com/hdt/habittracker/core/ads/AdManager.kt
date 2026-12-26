package com.hdt.habittracker.core.ads

import android.app.Activity
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.hdt.habittracker.core.config.AdSlot
import com.hdt.habittracker.core.config.AppConfig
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val READY_CHECK_INTERVAL = 100.milliseconds

/** How long an ad from the stored config waits for the new config. */
private val NEW_CONFIG_WAIT = 300.milliseconds

/** An ad that is on the screen pauses the activity below it much sooner. */
private val LOST_AD_TIMEOUT = 3.seconds

private val StartsKey = intPreferencesKey("app_starts")
private val LastInterstitialKey = longPreferencesKey("last_interstitial_at")

/** Follows the steps of a slot, keeps the limits and logs. [scope] has to live as long as the process. */
class AdManager(
    private val networks: List<AdNetwork>,
    private val dataStore: DataStore<Preferences>,
    private val analytics: Analytics,
    private val clock: Clock,
    private val scope: CoroutineScope,
    /** Null for a user who is never Plus, in tests. */
    private val billing: BillingRepository? = null,
) {
    private class Step(val network: AdNetwork, val ad: AdSource, val timeout: Duration)

    /** False for an SDK that does not start. That must not take the app down. */
    private val sdkStarts = ConcurrentHashMap<AdNetworkId, Deferred<Boolean>>()

    /** By preload id. A preloader must be started only once. */
    private val preloads = ConcurrentHashMap<String, Deferred<Boolean>>()

    /** The splash steps by the newest config of this start. */
    private val splashSteps = MutableStateFlow(emptyList<Step>())

    /** Preload ids of the splash steps that this start has asked for. */
    private var splashBegun: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private var splashTotal = Duration.ZERO

    private val openAd = MutableStateFlow(false)

    /** True while a full screen ad covers the app. What the user has to see waits until it is false. */
    val isAdOpen: StateFlow<Boolean> = openAd.asStateFlow()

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
        if (isPlus()) return@launch
        for (step in config.rewardSteps()) {
            step.network.retry(step.ad)
            // Null while the SDK is still starting. The preload goes on then.
            val started = withTimeoutOrNull(step.timeout) { preload(step) }
            if (started == true) awaitLoad(step, step.timeout)
            if (step.hasAd()) break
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
        // Plus gets no ad whatever a config says, so there is nothing to wait for.
        if (isPlus()) {
            splashSteps.value = emptyList()
            skipAppOpen(AdSkipReason.PLUS)
            return false
        }

        fun limit(by: AppConfig) = by.appOpenLimit(history[StartsKey] ?: 0, history, isOnline)

        fun use(by: AppConfig) {
            splashTotal = by.adSplash.totalTimeoutMs.milliseconds
            splashSteps.value = if (limit(by) == null) by.splashSteps() else emptyList()
            if (isOnline) initialize(by)
        }

        use(config)
        newConfig.invokeOnCompletion { changes.trySend(Unit) }
        // In the scope of the process: leaving the splash does not stop a load.
        val loader = scope.launch { loadInOrder(splashStart, begun, broken, changes) }
        var isNew = false
        var skipReason: AdSkipReason? = null
        try {
            while (true) {
                if (!isNew && newConfig.isCompleted) {
                    isNew = true
                    // The store can have answered in the meantime.
                    if (isPlus()) {
                        skipReason = AdSkipReason.PLUS
                        break
                    }
                    use(newConfig.await())
                }
                val steps = splashSteps.value
                val left = splashTotal - splashStart.elapsedNow()
                if (isNew && steps.isEmpty()) {
                    skipReason = limit(newConfig.await())
                    break
                }
                if (steps.any { it.ad.preloadId in begun && it.hasAd() }) {
                    // The new config can still turn this ad off.
                    if (!isNew) {
                        withTimeoutOrNull(minOf(NEW_CONFIG_WAIT, left)) { newConfig.join() }
                        if (newConfig.isCompleted) continue
                    }
                    break
                }
                if (isNew && steps.all { it.hasNoChance(begun, broken) }) {
                    skipReason = AdSkipReason.ERROR
                    break
                }
                if (!left.isPositive()) {
                    skipReason = AdSkipReason.TIMEOUT
                    break
                }
                withTimeoutOrNull(minOf(READY_CHECK_INTERVAL, left)) { changes.receive() }
            }
        } finally {
            loader.cancel()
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
            val isShown = AtomicBoolean()
            val isOver = AtomicBoolean()
            val listener = object : AdListener {
                override fun onShown() {
                    if (!isShown.compareAndSet(false, true)) return
                    if (!isOver.get()) openAd.value = true
                    AdLog.step("${step.ad.preloadId} is on the screen")
                    val waitMs = splashStart.elapsedNow().inWholeMilliseconds
                    analytics.log(
                        AnalyticsEvent.AdShow(AdPlacement.APP_OPEN, step.ad.format, step.network.name, waitMs),
                    )
                    val now = clock.millis()
                    scope.launch { dataStore.edit { it[LastInterstitialKey] = now } }
                }

                override fun onRevenue(value: Double, currency: Currency) = analytics.log(
                    AnalyticsEvent.AdRevenue(AdPlacement.APP_OPEN, step.network.name, value, currency),
                )
            }
            AdLog.step("${step.ad.preloadId} show")
            // Null when the ad got lost.
            val result = channelFlow {
                launch { send(step.showOrFail(activity, listener)) }
                isResumed.collectLatest { resumed ->
                    if (resumed) {
                        delay(LOST_AD_TIMEOUT)
                        send(null)
                    }
                }
            }.first()
            isOver.set(true)
            AdLog.step("${step.ad.preloadId} ended: $result")
            if (result is AdResult.Shown) listener.onShown()
            if (isShown.get()) return
            // A lost ad can still turn up, so no second one on top of it.
            if (result == null) break
        }
        skipAppOpen(AdSkipReason.ERROR)
    }

    private suspend fun isPlus() = billing?.plusStatus?.first() is PlusStatus.Active

    fun skipAppOpen(reason: AdSkipReason) {
        AdLog.step("no ad: $reason")
        analytics.log(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, reason))
    }

    private fun AppConfig.splashSteps() = steps("splash", adSplash)

    private fun AppConfig.rewardSteps() = steps("reward_freeze", adRewardFreeze)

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

    /** Returns when the ad is loading, or false when the SDK is broken. */
    private suspend fun preload(step: Step): Boolean =
        preloads.computeIfAbsent(step.ad.preloadId) {
            scope.async(start = CoroutineStart.LAZY) {
                startSdk(step.network).await() &&
                    succeeds("${step.ad.preloadId} preload") { step.network.preload(step.ad) }
            }
        }.await()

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
