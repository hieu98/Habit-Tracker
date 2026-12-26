package com.hdt.habittracker.core.ads

import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val RETRY_DELAYS = listOf(30.seconds, 60.seconds)

// The SDK does not say how long an ad is good for. An hour is what ad networks commonly allow.
private val EXPIRES_AFTER = 1.hours

/**
 * Keeps one ad of [load] ready, for an SDK without a preloader. After the last retry failed there
 * are no more loads until [retry]. [load] throws when there is no ad.
 */
class KeptAd<T : Any>(
    private val scope: CoroutineScope,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val load: suspend () -> T,
) {
    private var ad: T? = null
    private var loadedAt: TimeMark? = null
    private var loading: Job? = null
    private var hasGivenUp = false

    /** True after a load error, until an ad arrives. */
    @Volatile
    var hasFailed = false
        private set

    /** Loads an ad, unless there is one or one is on the way. */
    @Synchronized
    fun start() {
        if (ad != null || hasGivenUp || loading?.isActive == true) return
        loading = scope.launch {
            for (retryIn in RETRY_DELAYS + null) {
                try {
                    keep(load())
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    hasFailed = true
                    AdLog.step("no ad: $e")
                }
                if (retryIn != null) delay(retryIn)
            }
            giveUp()
        }
    }

    /** After a load error: loads at once, with all retries again. */
    @Synchronized
    fun retry() {
        if (ad != null || !hasFailed) return
        loading?.cancel()
        loading = null
        hasGivenUp = false
        hasFailed = false
        start()
    }

    @Synchronized
    fun isReady(): Boolean {
        if (ad != null && loadedAt!!.elapsedNow() >= EXPIRES_AFTER) {
            ad = null
            // The job that brought the old ad can still be on its way out.
            loading = null
            start()
        }
        return ad != null
    }

    /** Null when there is no ad. Call [start] for the next one when this one is closed. */
    @Synchronized
    fun take(): T? = if (isReady()) ad.also { ad = null } else null

    /** Throws the ad away and loads no more. */
    @Synchronized
    fun stop() {
        loading?.cancel()
        ad = null
        hasFailed = false
        hasGivenUp = true
    }

    @Synchronized
    private fun keep(loaded: T) {
        ad = loaded
        loadedAt = timeSource.markNow()
        hasFailed = false
    }

    @Synchronized
    private fun giveUp() {
        hasGivenUp = true
    }
}
