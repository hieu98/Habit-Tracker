package com.hdt.habittracker.core.ads

import android.app.Activity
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

    /** Returns when the ad is closed or could not be shown. */
    suspend fun show(activity: Activity, ad: AdSource, listener: AdListener): AdResult
}

/** Called on any thread, [onRevenue] also after the ad is closed. */
interface AdListener {
    /** The ad is on the screen. */
    fun onShown()

    fun onRevenue(value: Double, currency: Currency)
}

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
