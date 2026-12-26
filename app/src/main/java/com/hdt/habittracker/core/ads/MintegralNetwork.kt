package com.hdt.habittracker.core.ads

import android.app.Activity
import android.content.Context
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.AdNetworkId
import com.mbridge.msdk.newinterstitial.out.MBNewInterstitialHandler
import com.mbridge.msdk.newinterstitial.out.NewInterstitialListener
import com.mbridge.msdk.out.MBRewardVideoHandler
import com.mbridge.msdk.out.MBridgeIds
import com.mbridge.msdk.out.MBridgeSDKFactory
import com.mbridge.msdk.out.RewardInfo
import com.mbridge.msdk.out.RewardVideoListener
import com.mbridge.msdk.out.SDKInitStatusListener
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

// The public test ids of Mintegral. The app key is a sample that anyone can use, not a secret.
private const val APP_ID = "144002"
private const val APP_KEY = "7c22942b749fe6a6e361b675e96b3ee9"

// The test units come without a placement id.
private const val PLACEMENT_ID = ""

/** Reports no revenue. */
class MintegralNetwork(
    private val context: Context,
    private val scope: CoroutineScope,
) : KeptAdNetwork(scope) {

    override val name = AdNetworkId.MINTEGRAL

    override suspend fun initialize() = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val sdk = MBridgeSDKFactory.getMBridgeSDK()
            sdk.init(
                sdk.getMBConfigurationMap(APP_ID, APP_KEY),
                context,
                object : SDKInitStatusListener {
                    override fun onInitSuccess() {
                        if (continuation.isActive) continuation.resume(Unit)
                    }

                    override fun onInitFail(message: String?) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(IllegalStateException(message))
                        }
                    }
                },
            )
        }
    }

    // The handlers of the SDK belong to the main thread.
    override fun request(ad: AdSource, continuation: CancellableContinuation<Any>) {
        scope.launch(Dispatchers.Main) {
            try {
                load(ad, continuation)
            } catch (e: Exception) {
                continuation.failed(ad, e.toString())
            }
        }
    }

    private fun load(ad: AdSource, continuation: CancellableContinuation<Any>) {
        when (ad.format) {
            AdFormat.INTERSTITIAL -> MBNewInterstitialHandler(context, PLACEMENT_ID, ad.adUnit).let {
                it.setInterstitialVideoListener(object : InterstitialEvents() {
                    override fun onResourceLoadSuccess(ids: MBridgeIds?) = continuation.loaded(ad, it)
                    override fun onResourceLoadFail(ids: MBridgeIds?, message: String?) =
                        continuation.failed(ad, "$message")
                })
                it.load()
            }

            AdFormat.REWARDED -> MBRewardVideoHandler(context, PLACEMENT_ID, ad.adUnit).let {
                it.setRewardVideoListener(object : RewardEvents() {
                    override fun onVideoLoadSuccess(ids: MBridgeIds?) = continuation.loaded(ad, it)
                    override fun onVideoLoadFail(ids: MBridgeIds?, message: String?) =
                        continuation.failed(ad, "$message")
                })
                it.load()
            }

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
            is MBNewInterstitialHandler -> {
                loaded.setInterstitialVideoListener(object : InterstitialEvents() {
                    override fun onAdShow(ids: MBridgeIds?) = listener.onShown()
                    override fun onAdClicked(ids: MBridgeIds?) = listener.onClicked()
                    override fun onShowFail(ids: MBridgeIds?, message: String?) =
                        finish(AdResult.Failed("$message"))
                    override fun onAdClose(ids: MBridgeIds?, info: RewardInfo?) =
                        finish(AdResult.Shown(rewarded = false))
                })
                loaded.show(activity)
            }

            is MBRewardVideoHandler -> {
                loaded.setRewardVideoListener(object : RewardEvents() {
                    override fun onAdShow(ids: MBridgeIds?) = listener.onShown()
                    override fun onVideoAdClicked(ids: MBridgeIds?) = listener.onClicked()
                    override fun onShowFail(ids: MBridgeIds?, message: String?) =
                        finish(AdResult.Failed("$message"))
                    override fun onAdClose(ids: MBridgeIds?, info: RewardInfo?) {
                        val isComplete = info?.isCompleteView == true
                        if (isComplete) listener.onRewarded()
                        finish(AdResult.Shown(rewarded = isComplete))
                    }
                })
                loaded.show(activity)
            }
        }
    }
}

/** The callbacks of an interstitial, all empty. */
private open class InterstitialEvents : NewInterstitialListener {
    override fun onLoadCampaignSuccess(ids: MBridgeIds?) = Unit
    override fun onResourceLoadSuccess(ids: MBridgeIds?) = Unit
    override fun onResourceLoadFail(ids: MBridgeIds?, message: String?) = Unit
    override fun onAdShow(ids: MBridgeIds?) = Unit
    override fun onShowFail(ids: MBridgeIds?, message: String?) = Unit
    override fun onAdClose(ids: MBridgeIds?, info: RewardInfo?) = Unit
    override fun onAdClicked(ids: MBridgeIds?) = Unit
    override fun onVideoComplete(ids: MBridgeIds?) = Unit
    override fun onAdCloseWithNIReward(ids: MBridgeIds?, info: RewardInfo?) = Unit
    override fun onEndcardShow(ids: MBridgeIds?) = Unit
}

/** The callbacks of a rewarded video, all empty. */
private open class RewardEvents : RewardVideoListener {
    override fun onVideoLoadSuccess(ids: MBridgeIds?) = Unit
    override fun onLoadSuccess(ids: MBridgeIds?) = Unit
    override fun onVideoLoadFail(ids: MBridgeIds?, message: String?) = Unit
    override fun onAdShow(ids: MBridgeIds?) = Unit
    override fun onAdClose(ids: MBridgeIds?, info: RewardInfo?) = Unit
    override fun onShowFail(ids: MBridgeIds?, message: String?) = Unit
    override fun onVideoAdClicked(ids: MBridgeIds?) = Unit
    override fun onVideoComplete(ids: MBridgeIds?) = Unit
    override fun onEndcardShow(ids: MBridgeIds?) = Unit
}
