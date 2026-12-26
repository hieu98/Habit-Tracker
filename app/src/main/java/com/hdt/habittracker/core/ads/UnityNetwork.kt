package com.hdt.habittracker.core.ads

import android.app.Activity
import android.content.Context
import androidx.startup.AppInitializer
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.AdNetworkId
import com.unity3d.ads.InitializationConfiguration
import com.unity3d.ads.InterstitialAd
import com.unity3d.ads.InterstitialShowListener
import com.unity3d.ads.LoadConfiguration
import com.unity3d.ads.RewardedAd
import com.unity3d.ads.RewardedShowListener
import com.unity3d.ads.ShowConfiguration
import com.unity3d.ads.ShowFinishState
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsError
import com.unity3d.services.core.configuration.AdsSdkInitializer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

// The sample game id of Unity. Test mode must stay on: this is not an account of this app.
private const val GAME_ID = "14851"

/** Reports no revenue. */
class UnityNetwork(
    private val context: Context,
    scope: CoroutineScope,
) : KeptAdNetwork(scope) {

    override val name = AdNetworkId.UNITY

    override suspend fun initialize() = withContext(Dispatchers.IO) {
        // The manifest keeps this from running with the process.
        AppInitializer.getInstance(context).initializeComponent(AdsSdkInitializer::class.java)
        suspendCancellableCoroutine { continuation ->
            val config = InitializationConfiguration.Builder(GAME_ID)
                .withTestMode(true)
                .withContext(context)
                .build()
            UnityAds.initialize(config) { error ->
                if (!continuation.isActive) return@initialize
                if (error == null) {
                    continuation.resume(Unit)
                } else {
                    continuation.resumeWithException(IllegalStateException(error.describe()))
                }
            }
        }
    }

    override fun request(ad: AdSource, continuation: CancellableContinuation<Any>) {
        val config = LoadConfiguration.Builder(ad.adUnit).build()
        fun done(result: Any?, error: UnityAdsError?) {
            if (result != null) continuation.loaded(ad, result) else continuation.failed(ad, error.describe())
        }

        when (ad.format) {
            AdFormat.INTERSTITIAL -> InterstitialAd.load(config) { result, error -> done(result, error) }
            AdFormat.REWARDED -> RewardedAd.load(config) { result, error -> done(result, error) }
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
        val config = ShowConfiguration.Builder().build()
        when (loaded) {
            is InterstitialAd -> loaded.show(
                activity,
                config,
                object : InterstitialShowListener {
                    override fun onStarted(ad: InterstitialAd) = listener.onShown()
                    override fun onClicked(ad: InterstitialAd) = listener.onClicked()
                    override fun onCompleted(ad: InterstitialAd, state: ShowFinishState) =
                        finish(AdResult.Shown(rewarded = false))
                    override fun onFailed(ad: InterstitialAd, error: UnityAdsError) =
                        finish(AdResult.Failed(error.describe()))
                },
            )

            is RewardedAd -> {
                val rewarded = AtomicBoolean()
                loaded.show(
                    activity,
                    config,
                    object : RewardedShowListener {
                        override fun onStarted(ad: RewardedAd) = listener.onShown()
                        override fun onClicked(ad: RewardedAd) = listener.onClicked()
                        override fun onRewarded(ad: RewardedAd) {
                            rewarded.set(true)
                            listener.onRewarded()
                        }
                        override fun onCompleted(ad: RewardedAd, state: ShowFinishState) =
                            finish(AdResult.Shown(rewarded.get()))
                        override fun onFailed(ad: RewardedAd, error: UnityAdsError) =
                            finish(AdResult.Failed(error.describe()))
                    },
                )
            }
        }
    }

    private fun UnityAdsError?.describe() = "${this?.code} ${this?.message}"
}
