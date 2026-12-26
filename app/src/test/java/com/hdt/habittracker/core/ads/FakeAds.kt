package com.hdt.habittracker.core.ads

import android.app.Activity
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.hdt.habittracker.core.network.NetworkStatus
import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.FakeAnalytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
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

/** An ad opens at once in [show] and stays until the test calls [finish]. */
class FakeAdNetwork(
    override val name: AdNetworkId = AdNetworkId.ADMOB,
    var isReady: Boolean = true,
    var hasFailed: Boolean = false,
    /** For an SDK that forgets to say that the ad is on the screen. */
    private val reportsShown: Boolean = true,
) : AdNetwork {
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
        calls += "preload"
        preloaded += ad
    }

    override suspend fun isReady(ad: AdSource) = isReady && ad.adUnit !in notReady + failed

    override fun hasFailed(ad: AdSource) = hasFailed || ad.adUnit in failed

    override suspend fun show(activity: Activity, ad: AdSource, listener: AdListener): AdResult {
        calls += "show"
        shown += ad
        this.listener = listener
        return awaitAdResult { finish ->
            onFinish = finish
            if (reportsShown) listener.onShown()
        }
    }

    fun finish(result: AdResult = AdResult.Shown(rewarded = false)) = checkNotNull(onFinish)(result)
}
