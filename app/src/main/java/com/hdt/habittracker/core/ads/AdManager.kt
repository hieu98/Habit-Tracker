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
import java.time.Clock
import java.util.Currency
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlinx.coroutines.CancellationException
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
) {
    private class Step(val network: AdNetwork, val ad: AdSource, val timeout: Duration)

    /** False for an SDK that does not start. That must not take the app down. */
    private val sdkStarts = ConcurrentHashMap<AdNetworkId, Deferred<Boolean>>()

    /** By preload id. A preloader must be started only once. */
    private val preloads = ConcurrentHashMap<String, Deferred<Boolean>>()

    private var splashSteps = emptyList<Step>()

    private val openAd = MutableStateFlow(false)

    /** True while a full screen ad covers the app. What the user has to see waits until it is false. */
    val isAdOpen: StateFlow<Boolean> = openAd.asStateFlow()

    /** Starts the SDKs that [config] needs, and loads nothing yet. */
    fun initialize(config: AppConfig) {
        (config.splashSteps() + config.rewardSteps()).forEach { startSdk(it.network).start() }
    }

    /** Call it after the splash: a video would take the network and the main thread from its ad. */
    fun preloadReward(config: AppConfig) =
        config.rewardSteps().forEach { step -> scope.launch { preload(step) } }

    /**
     * Once per start of the app. Returns true when an ad is ready, and false when there will be
     * none. Waits until `total_timeout_ms` after [splashStart] at most.
     */
    suspend fun prepareAppOpen(
        config: AppConfig,
        splashStart: TimeMark,
        isOnline: Boolean = true,
    ): Boolean {
        val history = dataStore.edit { it[StartsKey] = (it[StartsKey] ?: 0) + 1 }
        splashSteps = config.splashSteps()
        val skipReason = config.appOpenLimit(history[StartsKey] ?: 0, history, isOnline)
            ?: awaitReady(splashSteps, splashStart, config.adSplash.totalTimeoutMs.milliseconds)
        if (skipReason != null) skipAppOpen(skipReason)
        return skipReason == null
    }

    /** Whether this start of the app can have an ad by [config]. Ask before [prepareAppOpen] counts the start. */
    suspend fun mayShowAppOpen(config: AppConfig, isOnline: Boolean): Boolean {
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
        for (step in splashSteps) {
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

    fun skipAppOpen(reason: AdSkipReason) {
        AdLog.step("no ad: $reason")
        analytics.log(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, reason))
    }

    private fun AppConfig.splashSteps() = steps("splash", adSplash)

    private fun AppConfig.rewardSteps() = steps("reward_freeze", adRewardFreeze)

    /** Without the steps of a network that is not in the app. */
    private fun AppConfig.steps(slotName: String, slot: AdSlot): List<Step> {
        if (!adsEnabled || !slot.isEnabled) return emptyList()
        return slot.steps.mapIndexedNotNull { index, step ->
            val network = networks.find { it.name == step.network } ?: return@mapIndexedNotNull null
            // With the unit, as another one can come from the server while the process lives on.
            val preloadId = "$slotName-$index-${step.format}-${step.adUnit}"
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

    /** Null when one of the [steps] is ready. */
    private suspend fun awaitReady(steps: List<Step>, splashStart: TimeMark, total: Duration): AdSkipReason? {
        val loadingSince = ConcurrentHashMap<Step, Duration>()
        val broken = ConcurrentHashMap.newKeySet<Step>()
        val changes = Channel<Unit>(Channel.CONFLATED)
        steps.forEach { step ->
            scope.launch {
                if (preload(step)) loadingSince[step] = splashStart.elapsedNow() else broken += step
                changes.trySend(Unit)
            }
        }

        /** An earlier step has priority until it fails or its own time is over. */
        suspend fun isDecided(): Boolean {
            for (step in steps) {
                if (step in broken) continue
                val since = loadingSince[step] ?: return false
                if (step.hasAd()) return true
                val hasTimeLeft = splashStart.elapsedNow() - since < step.timeout
                if (hasTimeLeft && !step.network.hasFailed(step.ad)) return false
            }
            return true
        }

        withTimeoutOrNull(total - splashStart.elapsedNow()) {
            while (!isDecided()) withTimeoutOrNull(READY_CHECK_INTERVAL) { changes.receive() }
        }
        return when {
            steps.any { it.hasAd() } -> null
            steps.all { it in broken || it.network.hasFailed(it.ad) } -> AdSkipReason.ERROR
            else -> AdSkipReason.TIMEOUT
        }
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
