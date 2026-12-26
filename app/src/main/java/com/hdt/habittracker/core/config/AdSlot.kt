package com.hdt.habittracker.core.config

import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.AdNetworkId
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The two looks of a native ad, SPEC-MONETIZATION section 3.12. */
enum class NativeLayout { MEDIUM_MEDIA_LEFT, MEDIUM_MEDIA_TOP }

/** One place for ads, SPEC-MONETIZATION section 2.1. [steps] has only the enabled ones, best first. */
data class AdSlot(
    val isEnabled: Boolean = true,
    val fromSession: Int = 1,
    val minGapMs: Int = 30_000,
    val totalTimeoutMs: Int = 30_000,
    val steps: List<AdStep>,
    /** Only the native ad of the splash: how long it stays before the interstitial opens. */
    val minShowMs: Int = 1_000,
    /** Only the native ads: `type_layout`. */
    val layout: NativeLayout = NativeLayout.MEDIUM_MEDIA_LEFT,
)

data class AdStep(
    val network: AdNetworkId,
    val format: AdFormat,
    val adUnit: String,
    val timeoutMs: Int,
)

// The public test ids of the four networks.
internal val DefaultSplashSlot = AdSlot(
    steps = listOf(
        AdStep(AdNetworkId.ADMOB, AdFormat.INTERSTITIAL, "ca-app-pub-3940256099942544/1033173712", 20_000),
        AdStep(AdNetworkId.ADMOB, AdFormat.APP_OPEN, "ca-app-pub-3940256099942544/9257395921", 20_000),
        AdStep(AdNetworkId.PANGLE, AdFormat.INTERSTITIAL, "980088188", 20_000),
        AdStep(AdNetworkId.MINTEGRAL, AdFormat.INTERSTITIAL, "462374", 20_000),
        AdStep(AdNetworkId.UNITY, AdFormat.INTERSTITIAL, "video", 20_000),
    ),
)

internal val DefaultRewardFreezeSlot = AdSlot(
    steps = listOf(
        AdStep(AdNetworkId.ADMOB, AdFormat.REWARDED, "ca-app-pub-3940256099942544/5224354917", 10_000),
        AdStep(AdNetworkId.PANGLE, AdFormat.REWARDED, "980088192", 10_000),
        AdStep(AdNetworkId.MINTEGRAL, AdFormat.REWARDED, "462372", 10_000),
        AdStep(AdNetworkId.UNITY, AdFormat.REWARDED, "rewardedVideo", 10_000),
    ),
)

internal val DefaultInterNavSlot = AdSlot(
    steps = DefaultSplashSlot.steps.filter { it.format == AdFormat.INTERSTITIAL },
)

internal val DefaultAppOpenResumeSlot = AdSlot(
    minGapMs = 0,
    steps = listOf(
        AdStep(AdNetworkId.ADMOB, AdFormat.APP_OPEN, "ca-app-pub-3940256099942544/9257395921", 20_000),
    ),
)

internal val DefaultNativeOnboardingSlot = AdSlot(
    steps = listOf(
        // The image before the video, which stands in its square frame with black bars.
        AdStep(AdNetworkId.ADMOB, AdFormat.NATIVE, "ca-app-pub-3940256099942544/2247696110", 15_000),
        AdStep(AdNetworkId.ADMOB, AdFormat.NATIVE, "ca-app-pub-3940256099942544/1044960115", 15_000),
    ),
)

internal val DefaultNativeSplashSlot =
    DefaultNativeOnboardingSlot.copy(layout = NativeLayout.MEDIUM_MEDIA_TOP)

private val networks = AdNetworkId.entries.associateBy { it.name.lowercase() }
private val layouts = NativeLayout.entries.associateBy { it.name.lowercase() }
private val formats = mapOf(
    "inter" to AdFormat.INTERSTITIAL,
    "app_open" to AdFormat.APP_OPEN,
    "rewarded" to AdFormat.REWARDED,
    "native" to AdFormat.NATIVE,
)

/**
 * Keeps only the steps of the network [name], the ones of [default] when there is none. An unknown
 * name changes nothing.
 */
internal fun AdSlot.only(name: String?, default: AdSlot): AdSlot {
    val network = networks[name] ?: return this
    return copy(steps = steps.filter { it.network == network }.ifEmpty { default.steps.filter { it.network == network } })
}

/** Reads a slot that takes only [allowed] formats. */
internal fun String.toAdSlot(default: AdSlot, allowed: Set<AdFormat>): AdSlot {
    val json = try {
        JSONObject(this)
    } catch (_: JSONException) {
        return default
    }
    val items = json.optJSONArray("list_ads")?.items()
    val valid = items?.mapNotNull { item ->
        val step = (item as? JSONObject)?.toAdStep(default.steps.first().timeoutMs, allowed)
        step?.let { item to it }
    }
    // An empty list turns the slot off, one with nothing but mistakes does not.
    if (!items.isNullOrEmpty() && valid.isNullOrEmpty()) return default
    return AdSlot(
        isEnabled = json.isEnabled(),
        fromSession = json.int("from_session", default.fromSession, 1..10),
        minGapMs = json.int("min_gap_ms", default.minGapMs, 0..86_400_000),
        totalTimeoutMs = json.int("total_timeout_ms", default.totalTimeoutMs, 3_000..30_000),
        minShowMs = json.int("min_show_ms", default.minShowMs, 0..5_000),
        layout = layouts[json.opt("type_layout")] ?: default.layout,
        steps = valid?.filter { (item, _) -> item.isEnabled() }?.map { (_, step) -> step } ?: default.steps,
    )
}

private fun JSONObject.toAdStep(defaultTimeoutMs: Int, allowed: Set<AdFormat>): AdStep? {
    val network = networks[opt("network")] ?: return null
    val format = formats[opt("type")]?.takeIf { it in allowed } ?: return null
    // Only AdMob has app open and native ads in this app.
    val isAdMobOnly = format == AdFormat.APP_OPEN || format == AdFormat.NATIVE
    if (network != AdNetworkId.ADMOB && isAdMobOnly) return null
    val adUnit = (opt("ad_unit") as? String)?.trim()?.ifEmpty { null } ?: return null
    return AdStep(network, format, adUnit, int("timeout_ms", defaultTimeoutMs, 1_000..30_000))
}

private fun JSONArray.items(): List<Any?> = List(length()) { opt(it) }

private fun JSONObject.isEnabled(): Boolean = opt("enable") as? Boolean ?: true

private fun JSONObject.int(key: String, default: Int, range: IntRange): Int =
    (opt(key) as? Int)?.takeIf { it in range } ?: default
