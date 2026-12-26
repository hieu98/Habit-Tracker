package com.hdt.habittracker.core.ads

import android.app.Activity
import android.content.Context
import android.view.View
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.hdt.habittracker.core.network.NetworkStatus
import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.PlusStatus
import com.hdt.habittracker.domain.ProductOffer
import com.hdt.habittracker.domain.ProductsResult
import com.hdt.habittracker.domain.PurchaseResult
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.koin.dsl.module

/** Replaces the real SDKs in tests that open the activity for something else. */
val noAds = module {
    single<NetworkStatus> { NetworkStatus { true } }
    single { AdManager(emptyList(), InMemoryPreferences(), FakeAnalytics(), get(), CoroutineScope(Dispatchers.Unconfined)) }
    single<ConsentSdk> { FakeConsentSdk() }
}

/** By default like the test app id: the update works and there is nothing to ask. */
class FakeConsentSdk(
    var updates: suspend () -> Boolean = { true },
    var isAllowed: Boolean = true,
    /** Null for no form. */
    var form: ConsentForm? = null,
    override val isPrivacyOptionsRequired: Boolean = false,
    /** Runs while the form loads. */
    var formLoad: suspend () -> Unit = {},
) : ConsentSdk {
    override suspend fun update(activity: Activity) = updates()
    override val isFormRequired get() = form != null
    override suspend fun loadForm(activity: Activity): ConsentForm? {
        formLoad()
        return form
    }
    override fun canRequestAds() = isAllowed
    override fun showPrivacyOptions(activity: Activity) = Unit
}

class InMemoryPreferences : DataStore<Preferences> {
    override val data = MutableStateFlow(emptyPreferences())

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
        transform(data.value).also { data.value = it }
}

class FakeNativeContent : NativeContent {
    var isDestroyed = false
    override fun view(context: Context, style: NativeStyle) = View(context)
    override fun destroy() {
        isDestroyed = true
    }
}

class PlusBilling : BillingRepository {
    override val plusStatus = flowOf<PlusStatus>(PlusStatus.Active("plus_yearly", LocalDate.EPOCH, null))
    override suspend fun connect(products: List<ProductOffer>) = Unit
    override suspend fun products() = ProductsResult.Unavailable
    override suspend fun buy(productId: String, offerId: String) = PurchaseResult.Cancelled
    override suspend fun restore() = false
    override suspend fun cancel() = Unit
}

/** An ad opens at once in [show] and stays until the test calls [finish]. */
class FakeAdNetwork(
    override val name: AdNetworkId = AdNetworkId.ADMOB,
    var isReady: Boolean = true,
    var hasFailed: Boolean = false,
    /** For an SDK that forgets to say that the ad is on the screen. */
    private val reportsShown: Boolean = true,
    /** Without it the native ad of the splash fails at once and leaves no trace in [preloaded]. */
    private val hasSplashNative: Boolean = false,
) : AdNetwork {
    private fun isMissing(ad: AdSource) = !hasSplashNative && ad.preloadId.startsWith("native_splash")

    val calls = mutableListOf<String>()
    val preloaded = mutableListOf<AdSource>()
    val shown = mutableListOf<AdSource>()

    /** Ad units that differ from [isReady] and [hasFailed]. */
    val notReady = mutableSetOf<String>()
    val failed = mutableSetOf<String>()

    lateinit var listener: AdListener
    private var onFinish: ((AdResult) -> Unit)? = null
    val showCount get() = shown.size

    override suspend fun initialize() {
        calls += "initialize"
    }

    override suspend fun preload(ad: AdSource) {
        if (isMissing(ad)) return
        calls += "preload"
        preloaded += ad
    }

    /** Without the ads that were never loaded. */
    val dropped = mutableListOf<AdSource>()

    override suspend fun drop(ad: AdSource) {
        if (ad in preloaded) dropped += ad
    }

    override suspend fun isReady(ad: AdSource) =
        !isMissing(ad) && isReady && ad.adUnit !in notReady + failed

    override fun hasFailed(ad: AdSource) = isMissing(ad) || hasFailed || ad.adUnit in failed

    override suspend fun show(activity: Activity, ad: AdSource, listener: AdListener): AdResult {
        calls += "show"
        shown += ad
        this.listener = listener
        return awaitAdResult { finish ->
            onFinish = finish
            if (reportsShown) listener.onShown()
        }
    }

    override suspend fun takeNative(ad: AdSource, listener: AdListener): NativeContent = FakeNativeContent()

    fun finish(result: AdResult = AdResult.Shown(rewarded = false)) = checkNotNull(onFinish)(result)
}
