package com.hdt.habittracker.core.ads

import android.app.Activity
import android.content.Context
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.appopen.AppOpenAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.appopen.AppOpenAdPreloader
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.AdValue
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.common.PreloadCallback
import com.google.android.libraries.ads.mobile.sdk.common.PreloadConfiguration
import com.google.android.libraries.ads.mobile.sdk.common.ResponseInfo
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdPreloader
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAd
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdLoadResult
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdPreloader
import com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdRequest
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAdPreloader
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.AdNetworkId
import java.util.Currency
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The public test id of Google.
private const val APP_ID = "ca-app-pub-3940256099942544~3347511713"

/** The preloaders load the next ad and try again after an error by themselves. */
class AdMobNetwork(private val context: Context) : AdNetwork {

    override val name = AdNetworkId.ADMOB

    /** By preload id. */
    private val failed = ConcurrentHashMap<String, LoadAdError>()

    /** By preload id, for the log: the callbacks only know the id. */
    private val formats = ConcurrentHashMap<String, AdFormat>()

    /**
     * The SDK can be used as soon as the call returns. Its callback is about the adapters of the
     * mediation, which this app does not use. Waiting for it costs the splash its ad.
     */
    override suspend fun initialize() = withContext(Dispatchers.IO) {
        // The popup of the validator covers the buttons of the app with test ads.
        val config = InitializationConfig.Builder(APP_ID).setNativeValidatorDisabled().build()
        MobileAds.initialize(context, config) {
            AdLog.step("$name adapters are done")
        }
    }

    override suspend fun preload(ad: AdSource) = withContext(Dispatchers.IO) {
        val config = PreloadConfiguration(AdRequest.Builder(ad.adUnit).build(), bufferSize = 1)
        formats[ad.preloadId] = ad.format
        when (ad.format) {
            AdFormat.INTERSTITIAL -> InterstitialAdPreloader.start(ad.preloadId, config, preloadCallback)
            AdFormat.APP_OPEN -> AppOpenAdPreloader.start(ad.preloadId, config, preloadCallback)
            AdFormat.REWARDED -> RewardedAdPreloader.start(ad.preloadId, config, preloadCallback)
            AdFormat.NATIVE -> startNative(ad)
        }
        Unit
    }

    /** The SDK does not allow calls to a preloader in here. */
    private val preloadCallback = object : PreloadCallback {
        override fun onAdPreloaded(preloadId: String, responseInfo: ResponseInfo) {
            failed -= preloadId
            formats[preloadId]?.let { AdLog.result(name, it, "loaded") }
        }

        override fun onAdFailedToPreload(preloadId: String, adError: LoadAdError) {
            failed[preloadId] = adError
            formats[preloadId]?.let { AdLog.result(name, it, "did not load: $adError") }
        }

        override fun onAdsExhausted(preloadId: String) = Unit
    }

    override suspend fun isReady(ad: AdSource): Boolean = withContext(Dispatchers.IO) {
        when (ad.format) {
            AdFormat.INTERSTITIAL -> InterstitialAdPreloader.isAdAvailable(ad.preloadId)
            AdFormat.APP_OPEN -> AppOpenAdPreloader.isAdAvailable(ad.preloadId)
            AdFormat.REWARDED -> RewardedAdPreloader.isAdAvailable(ad.preloadId)
            AdFormat.NATIVE -> NativeAdPreloader.isAdAvailable(ad.preloadId)
        }
    }

    override fun hasFailed(ad: AdSource): Boolean = failed.containsKey(ad.preloadId)

    override fun loadError(ad: AdSource): String? = failed[ad.preloadId]?.toString()

    /**
     * The preloader tries again by itself, so there is only the old error to forget. Any other error
     * than a lost network would make the splash wait for an ad that Google does not have.
     */
    override fun retry(ad: AdSource) {
        failed.computeIfPresent(ad.preloadId) { _, error ->
            error.takeIf { it.code != LoadAdError.ErrorCode.NETWORK_ERROR }
        }
    }

    override suspend fun show(activity: Activity, ad: AdSource, listener: AdListener): AdResult =
        when (ad.format) {
            AdFormat.INTERSTITIAL -> showInterstitial(activity, ad.preloadId, listener)
            AdFormat.APP_OPEN -> showAppOpen(activity, ad.preloadId, listener)
            AdFormat.REWARDED -> showRewarded(activity, ad.preloadId, listener)
            AdFormat.NATIVE -> AdResult.Failed("a native ad is part of a screen")
        }

    private fun startNative(ad: AdSource) {
        val request = NativeAdRequest.Builder(ad.adUnit, listOf(NativeAd.NativeAdType.NATIVE)).build()
        NativeAdPreloader.start(ad.preloadId, PreloadConfiguration(request, bufferSize = 1), preloadCallback)
    }

    override suspend fun takeNative(ad: AdSource, listener: AdListener): NativeContent? {
        val result = withContext(Dispatchers.IO) { NativeAdPreloader.pollAd(ad.preloadId) }
        val native = (result as? NativeAdLoadResult.NativeAdSuccess)?.ad ?: return null
        native.adEventCallback = object : NativeAdEventCallback {
            override fun onAdImpression() = listener.onShown()

            override fun onAdClicked() = listener.onClicked()

            override fun onAdPaid(value: AdValue) = listener.onPaid(value)
        }
        return AdMobNativeContent(native)
    }

    override suspend fun drop(ad: AdSource) = withContext(Dispatchers.IO) {
        when (ad.format) {
            AdFormat.INTERSTITIAL -> InterstitialAdPreloader.destroy(ad.preloadId)
            AdFormat.APP_OPEN -> AppOpenAdPreloader.destroy(ad.preloadId)
            AdFormat.REWARDED -> RewardedAdPreloader.destroy(ad.preloadId)
            AdFormat.NATIVE -> NativeAdPreloader.destroy(ad.preloadId)
        }
        // Any error, not only a lost network: the next preloader of this id is a new one.
        failed -= ad.preloadId
    }

    private suspend fun showInterstitial(
        activity: Activity,
        preloadId: String,
        listener: AdListener,
    ): AdResult {
        val ad = withContext(Dispatchers.IO) { InterstitialAdPreloader.pollAd(preloadId) }
            ?: return AdResult.Failed("no ad")
        return awaitAdResult { finish ->
            ad.adEventCallback = object : InterstitialAdEventCallback {
                override fun onAdShowedFullScreenContent() = listener.onShown()

                override fun onAdClicked() = listener.onClicked()

                override fun onAdDismissedFullScreenContent() = finish(AdResult.Shown(rewarded = false))

                override fun onAdFailedToShowFullScreenContent(
                    fullScreenContentError: FullScreenContentError,
                ) = finish(AdResult.Failed(fullScreenContentError.toString()))

                override fun onAdPaid(value: AdValue) = listener.onPaid(value)
            }
            ad.show(activity)
        }
    }

    private suspend fun showAppOpen(
        activity: Activity,
        preloadId: String,
        listener: AdListener,
    ): AdResult {
        val ad = withContext(Dispatchers.IO) { AppOpenAdPreloader.pollAd(preloadId) }
            ?: return AdResult.Failed("no ad")
        return awaitAdResult { finish ->
            ad.adEventCallback = object : AppOpenAdEventCallback {
                override fun onAdShowedFullScreenContent() = listener.onShown()

                override fun onAdClicked() = listener.onClicked()

                override fun onAdDismissedFullScreenContent() = finish(AdResult.Shown(rewarded = false))

                override fun onAdFailedToShowFullScreenContent(
                    fullScreenContentError: FullScreenContentError,
                ) = finish(AdResult.Failed(fullScreenContentError.toString()))

                override fun onAdPaid(value: AdValue) = listener.onPaid(value)
            }
            ad.show(activity)
        }
    }

    private suspend fun showRewarded(
        activity: Activity,
        preloadId: String,
        listener: AdListener,
    ): AdResult {
        val ad = withContext(Dispatchers.IO) { RewardedAdPreloader.pollAd(preloadId) }
            ?: return AdResult.Failed("no ad")
        val rewarded = AtomicBoolean()
        return awaitAdResult { finish ->
            ad.adEventCallback = object : RewardedAdEventCallback {
                override fun onAdShowedFullScreenContent() = listener.onShown()

                override fun onAdClicked() = listener.onClicked()

                override fun onAdDismissedFullScreenContent() = finish(AdResult.Shown(rewarded.get()))

                override fun onAdFailedToShowFullScreenContent(
                    fullScreenContentError: FullScreenContentError,
                ) = finish(AdResult.Failed(fullScreenContentError.toString()))

                override fun onAdPaid(value: AdValue) = listener.onPaid(value)
            }
            ad.show(activity) {
                rewarded.set(true)
                listener.onRewarded()
            }
        }
    }

    private fun AdListener.onPaid(value: AdValue) {
        // Throws for a code that is not in ISO 4217.
        val currency = runCatching { Currency.getInstance(value.currencyCode) }.getOrNull() ?: return
        onRevenue(value.valueMicros / 1_000_000.0, currency)
    }
}
