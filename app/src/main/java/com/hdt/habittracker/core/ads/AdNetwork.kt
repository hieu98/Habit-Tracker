package com.hdt.habittracker.core.ads

import android.app.Activity
import android.content.Context
import android.view.View
import com.hdt.habittracker.core.config.NativeLayout
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.AdNetworkId
import java.util.Currency
import kotlinx.coroutines.CompletableDeferred

/** One step of a slot. Two steps can have the same [adUnit], but never the same [preloadId]. */
data class AdSource(val preloadId: String, val format: AdFormat, val adUnit: String)

/** One ads SDK. [AdManager] calls [initialize] once per process, and then [preload] once per ad. */
interface AdNetwork {
    val name: AdNetworkId

    /** True for an SDK that starts only when one of its ads is loaded, not with the splash. */
    val startsLate: Boolean get() = false

    /** Returns when the SDK is ready for [preload]. */
    suspend fun initialize()

    /** Keeps one ad ready from now on. */
    suspend fun preload(ad: AdSource)

    /**
     * A new start of the app in the same process wants [ad], or the network is back. [ad] may have
     * failed before, and [hasFailed] must not report an error that no longer says anything.
     */
    fun retry(ad: AdSource) = Unit

    /** Can throw while [initialize] is still running. */
    suspend fun isReady(ad: AdSource): Boolean

    /** True after a load error, until an ad arrives. */
    fun hasFailed(ad: AdSource): Boolean

    /** What the SDK said about the load error of [ad], or null. For the test tools. */
    fun loadError(ad: AdSource): String? = if (hasFailed(ad)) "load failed" else null

    /** A loaded native ad, or null. [ad] must have the format NATIVE. */
    suspend fun takeNative(ad: AdSource, listener: AdListener): NativeContent? = null

    /**
     * Stops the preload, throws the ad away and forgets its load error. For a native ad, which only
     * one screen needs, and for all ads when the user may no longer get any.
     */
    suspend fun drop(ad: AdSource) = Unit

    /** Returns when the ad is closed or could not be shown. */
    suspend fun show(activity: Activity, ad: AdSource, listener: AdListener): AdResult
}

/** Called on any thread, [onRevenue] also after the ad is closed. */
interface AdListener {
    /** The ad is on the screen. */
    fun onShown()

    fun onRevenue(value: Double, currency: Currency)

    /** The user has watched enough of a rewarded video. Can come before the video is closed. */
    fun onRewarded() = Unit

    /** The user tapped the ad, which may take them out of the app. */
    fun onClicked() = Unit
}

/** A loaded native ad. It is drawn inside a screen. */
interface NativeContent {
    fun view(context: Context, style: NativeStyle): View

    fun destroy()
}

/** Colors of the theme as ARGB. */
data class NativeStyle(
    val ink: Int,
    val ink2: Int,
    val background: Int,
    val button: Int,
    val badge: Int = button,
    val badgeBorder: Int = badge,
    val layout: NativeLayout = NativeLayout.MEDIUM_MEDIA_LEFT,
    /** In dp, only for [NativeLayout.MEDIUM_MEDIA_TOP]. */
    val mediaHeight: Int = 130,
)

sealed interface AdResult {
    data class Shown(val rewarded: Boolean) : AdResult
    data class Failed(val reason: String) : AdResult
}

/** Turns the callbacks of an SDK into one result. An SDK can report the end of an ad twice. */
suspend fun awaitAdResult(show: (finish: (AdResult) -> Unit) -> Unit): AdResult {
    val result = CompletableDeferred<AdResult>()
    show { result.complete(it) }
    return result.await()
}
