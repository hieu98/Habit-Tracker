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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

// The public test id of Pangle.
private const val APP_ID = "8025677"

/** Reports no revenue: the SDK has no callback for it. */
class PangleNetwork(
    private val context: Context,
    scope: CoroutineScope,
) : KeptAdNetwork(scope) {

    override val name = AdNetworkId.PANGLE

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

    override fun request(ad: AdSource, continuation: CancellableContinuation<Any>) {
        fun failed(error: PAGErrorModel) =
            continuation.failed(ad, "${error.errorCode} ${error.errorMessage}")

        when (ad.format) {
            AdFormat.INTERSTITIAL -> PAGInterstitialAd.loadAd(
                ad.adUnit,
                PAGInterstitialRequest(),
                object : PAGInterstitialAdLoadCallback {
                    override fun onAdLoaded(result: PAGInterstitialAd) = continuation.loaded(ad, result)
                    override fun onError(error: PAGErrorModel) = failed(error)
                },
            )

            AdFormat.REWARDED -> PAGRewardedAd.loadAd(
                ad.adUnit,
                PAGRewardedRequest(),
                object : PAGRewardedAdLoadCallback {
                    override fun onAdLoaded(result: PAGRewardedAd) = continuation.loaded(ad, result)
                    override fun onError(error: PAGErrorModel) = failed(error)
                },
            )

            // The config never has such a step.
            AdFormat.APP_OPEN, AdFormat.NATIVE -> continuation.failed(ad, "only AdMob has it")
        }
    }

    override fun display(
        loaded: Any,
        activity: Activity,
        listener: AdListener,
        finish: (AdResult) -> Unit,
    ) {
        when (loaded) {
            is PAGInterstitialAd -> loaded.show(activity, listener, finish)
            is PAGRewardedAd -> loaded.show(activity, listener, finish)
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

                override fun onAdClicked() = listener.onClicked()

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

                override fun onAdClicked() = listener.onClicked()

                override fun onUserEarnedReward(item: PAGRewardItem) {
                    rewarded.set(true)
                    listener.onRewarded()
                }

                override fun onAdDismissed() = finish(AdResult.Shown(rewarded.get()))

                override fun onAdShowFailed(error: PAGErrorModel) =
                    finish(AdResult.Failed("${error.errorCode} ${error.errorMessage}"))
            },
        )
        show(activity)
    }
}
