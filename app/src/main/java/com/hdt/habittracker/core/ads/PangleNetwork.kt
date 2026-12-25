package com.hdt.habittracker.core.ads

import android.app.Activity
import android.content.Context
import com.bytedance.sdk.openadsdk.api.init.PAGConfig
import com.bytedance.sdk.openadsdk.api.init.PAGSdk
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialAd
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialAdInteractionCallback
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialAdLoadCallback
import com.bytedance.sdk.openadsdk.api.interstitial.PAGInterstitialRequest
import com.bytedance.sdk.openadsdk.api.model.PAGErrorModel
import com.bytedance.sdk.openadsdk.api.reward.PAGRewardItem
import com.bytedance.sdk.openadsdk.api.reward.PAGRewardedAd
import com.bytedance.sdk.openadsdk.api.reward.PAGRewardedAdInteractionCallback
import com.bytedance.sdk.openadsdk.api.reward.PAGRewardedAdLoadCallback
import com.bytedance.sdk.openadsdk.api.reward.PAGRewardedRequest
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.AdNetworkId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

// The public test id of Pangle.
private const val APP_ID = "8025677"

/** Reports no revenue: the SDK has no callback for it. */
class PangleNetwork(
    private val context: Context,
    private val scope: CoroutineScope,
) : AdNetwork {

    override val name = AdNetworkId.PANGLE

    // Each SDK makes the splash slower, and this one is only the fallback.
    override val startsLate = true

    /** By preload id. */
    private val ads = ConcurrentHashMap<String, KeptAd<Any>>()

    override suspend fun initialize() = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            PAGSdk.init(
                context,
                PAGConfig.Builder().appId(APP_ID).build(),
                object : PAGSdk.PAGInitCallback {
                    override fun success() {
                        if (continuation.isActive) continuation.resume(Unit)
                    }

                    override fun fail(code: Int, message: String?) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(IllegalStateException("$code $message"))
                        }
                    }
                },
            )
        }
    }

    override suspend fun preload(ad: AdSource) {
        ads.computeIfAbsent(ad.preloadId) { KeptAd(scope) { load(ad) } }.start()
    }

    private suspend fun load(ad: AdSource): Any = suspendCancellableCoroutine { continuation ->
        fun loaded(result: Any) {
            AdLog.step("$name ${ad.preloadId} is loaded")
            if (continuation.isActive) continuation.resume(result)
        }

        fun failed(error: PAGErrorModel) {
            val reason = "${ad.preloadId}: ${error.errorCode} ${error.errorMessage}"
            if (continuation.isActive) continuation.resumeWithException(IllegalStateException(reason))
        }

        when (ad.format) {
            AdFormat.INTERSTITIAL -> PAGInterstitialAd.loadAd(
                ad.adUnit,
                PAGInterstitialRequest(),
                object : PAGInterstitialAdLoadCallback {
                    override fun onAdLoaded(result: PAGInterstitialAd) = loaded(result)
                    override fun onError(error: PAGErrorModel) = failed(error)
                },
            )

            AdFormat.REWARDED -> PAGRewardedAd.loadAd(
                ad.adUnit,
                PAGRewardedRequest(),
                object : PAGRewardedAdLoadCallback {
                    override fun onAdLoaded(result: PAGRewardedAd) = loaded(result)
                    override fun onError(error: PAGErrorModel) = failed(error)
                },
            )

            // The config never has such a step.
            AdFormat.APP_OPEN -> continuation.resumeWithException(IllegalStateException("no app open"))
        }
    }

    override suspend fun isReady(ad: AdSource): Boolean = ads[ad.preloadId]?.isReady() == true

    override fun hasFailed(ad: AdSource): Boolean = ads[ad.preloadId]?.hasFailed == true

    override suspend fun show(activity: Activity, ad: AdSource, listener: AdListener): AdResult {
        val kept = ads[ad.preloadId] ?: return AdResult.Failed("no ad")
        val loaded = kept.take() ?: return AdResult.Failed("no ad")
        return try {
            withContext(Dispatchers.Main.immediate) {
                awaitAdResult { finish ->
                    when (loaded) {
                        is PAGInterstitialAd -> loaded.show(activity, listener, finish)
                        is PAGRewardedAd -> loaded.show(activity, listener, finish)
                    }
                }
            }
        } finally {
            kept.start()
        }
    }

    private fun PAGInterstitialAd.show(
        activity: Activity,
        listener: AdListener,
        finish: (AdResult) -> Unit,
    ) {
        setAdInteractionCallback(
            object : PAGInterstitialAdInteractionCallback() {
                override fun onAdShowed() = listener.onShown()

                override fun onAdDismissed() = finish(AdResult.Shown(rewarded = false))

                override fun onAdShowFailed(error: PAGErrorModel) =
                    finish(AdResult.Failed("${error.errorCode} ${error.errorMessage}"))
            },
        )
        show(activity)
    }

    private fun PAGRewardedAd.show(
        activity: Activity,
        listener: AdListener,
        finish: (AdResult) -> Unit,
    ) {
        val rewarded = AtomicBoolean()
        setAdInteractionCallback(
            object : PAGRewardedAdInteractionCallback() {
                override fun onAdShowed() = listener.onShown()

                override fun onUserEarnedReward(item: PAGRewardItem) = rewarded.set(true)

                override fun onAdDismissed() = finish(AdResult.Shown(rewarded.get()))

                override fun onAdShowFailed(error: PAGErrorModel) =
                    finish(AdResult.Failed("${error.errorCode} ${error.errorMessage}"))
            },
        )
        show(activity)
    }
}
