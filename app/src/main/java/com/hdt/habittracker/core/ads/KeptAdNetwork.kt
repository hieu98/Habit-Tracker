package com.hdt.habittracker.core.ads

import android.app.Activity
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * A network whose SDK has no preloader, so [KeptAd] keeps the ads. Such an SDK starts late, as each
 * one makes the splash slower.
 */
abstract class KeptAdNetwork(private val scope: CoroutineScope) : AdNetwork {

    override val startsLate = true

    /** By preload id. */
    private val ads = ConcurrentHashMap<String, KeptAd<Any>>()

    /** By preload id, what the SDK said last. */
    private val errors = ConcurrentHashMap<String, String>()

    /** Asks the SDK for one ad. Call [loaded] or [failed] from its callback. */
    protected abstract fun request(ad: AdSource, continuation: CancellableContinuation<Any>)

    /** Shows what [request] has brought. Runs on the main thread. */
    protected abstract fun display(
        loaded: Any,
        activity: Activity,
        listener: AdListener,
        finish: (AdResult) -> Unit,
    )

    protected fun CancellableContinuation<Any>.loaded(ad: AdSource, result: Any) {
        AdLog.result(name, ad.format, "loaded")
        if (isActive) resume(result)
    }

    protected fun CancellableContinuation<Any>.failed(ad: AdSource, reason: String) {
        errors[ad.preloadId] = reason
        AdLog.result(name, ad.format, "did not load: $reason")
        if (isActive) resumeWithException(IllegalStateException("${ad.preloadId}: $reason"))
    }

    override suspend fun preload(ad: AdSource) {
        ads.computeIfAbsent(ad.preloadId) {
            KeptAd(scope) { suspendCancellableCoroutine { request(ad, it) } }
        }.start()
    }

    override fun retry(ad: AdSource) {
        ads[ad.preloadId]?.retry()
    }

    override suspend fun isReady(ad: AdSource): Boolean = ads[ad.preloadId]?.isReady() == true

    override fun hasFailed(ad: AdSource): Boolean = ads[ad.preloadId]?.hasFailed == true

    override fun loadError(ad: AdSource): String? =
        if (hasFailed(ad)) errors[ad.preloadId] ?: "load failed" else null

    override suspend fun drop(ad: AdSource) {
        errors -= ad.preloadId
        ads.remove(ad.preloadId)?.stop()
    }

    override suspend fun show(activity: Activity, ad: AdSource, listener: AdListener): AdResult {
        val kept = ads[ad.preloadId] ?: return AdResult.Failed("no ad")
        val loaded = kept.take() ?: return AdResult.Failed("no ad")
        return try {
            withContext(Dispatchers.Main.immediate) {
                activity.application.withCenteredAds {
                    awaitAdResult { finish -> display(loaded, activity, listener, finish) }
                }
            }
        } finally {
            kept.start()
        }
    }
}
