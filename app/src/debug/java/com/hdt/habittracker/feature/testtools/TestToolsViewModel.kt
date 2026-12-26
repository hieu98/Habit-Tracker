package com.hdt.habittracker.feature.testtools

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.R
import com.hdt.habittracker.core.ads.AdLog
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.AdStepInfo
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.paywall.Paywall
import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.PaywallTrigger
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val BUTTON_TIMEOUT = 15.seconds

data class ConfigValue(val key: String, val value: String, val isRemote: Boolean)

data class TestToolsUiState(
    val values: List<ConfigValue> = emptyList(),
    /** Null follows Remote Config. */
    val network: AdNetworkId? = null,
    val steps: List<AdStepInfo> = emptyList(),
    val log: List<String> = emptyList(),
    val isOff: Boolean = false,
    /** The result of the last button. */
    val message: Int? = null,
)

class TestToolsViewModel(
    private val remote: RemoteValues,
    private val config: ConfigRepository,
    private val ads: AdManager,
    private val paywall: Paywall,
) : ViewModel() {

    private val state = MutableStateFlow(TestToolsUiState())
    val uiState: StateFlow<TestToolsUiState> = state.asStateFlow()

    /** The SDKs report nothing by themselves, so the screen asks again and again. */
    suspend fun refresh() {
        val values = configValues(remote.active())
        val network = config.pickedNetwork()
        val steps = ads.stepStates(config.current())
        val isOff = config.isMonetizationOff()
        state.update {
            it.copy(values = values, network = network, steps = steps, log = AdLog.recent(), isOff = isOff)
        }
    }

    fun pickNetwork(network: AdNetworkId?) = viewModelScope.launch {
        config.pickNetwork(network)
        refresh()
    }

    fun setOff(isOff: Boolean) = viewModelScope.launch {
        config.setMonetizationOff(isOff)
        refresh()
    }

    /** Only the values shown here change: the app keeps its config until the next start. */
    fun reload() = viewModelScope.launch {
        button {
            withTimeoutOrNull(BUTTON_TIMEOUT) { remote.fetchAndActivate() }
            R.string.test_tools_done
        }
    }

    /**
     * Without the limit of frequency. Call the two ad buttons in the scope of the screen: an ad
     * that arrives after the screen was left must not show.
     */
    suspend fun showInterstitial(activity: Activity, isResumed: StateFlow<Boolean>) = button {
        val now = config.current().let { it.copy(adInterNav = it.adInterNav.copy(minGapMs = 0)) }
        val isShown = withTimeoutOrNull(BUTTON_TIMEOUT) { ads.awaitInterstitial(now) } != null &&
            ads.showBetweenScreens(activity, isResumed) { now }
        if (isShown) R.string.test_tools_done else R.string.test_tools_no_ad
    }

    /** Gives no freeze. */
    suspend fun showVideo(activity: Activity, isResumed: StateFlow<Boolean>) = button {
        val now = config.current()
        val isShown = withTimeoutOrNull(BUTTON_TIMEOUT) { ads.awaitReward(now) } != null &&
            ads.showReward(activity, isResumed, now) {}
        if (isShown) R.string.test_tools_done else R.string.test_tools_no_ad
    }

    fun openPaywall() = viewModelScope.launch {
        button {
            if (paywall.isOnSale.first()) {
                paywall.show(PaywallTrigger.SETTINGS)
                R.string.test_tools_done
            } else {
                R.string.test_tools_nothing_to_sell
            }
        }
    }

    private suspend fun button(action: suspend () -> Int) {
        state.update { it.copy(message = R.string.test_tools_working) }
        var result: Int? = null
        try {
            result = action()
        } finally {
            // Null when the screen was left: this object lives on and must not say "working" forever.
            state.update { it.copy(message = result) }
        }
        refresh()
    }

    /** Only the keys of the app, so that nothing else from the console shows up here. */
    private fun configValues(remote: Map<String, String>): List<ConfigValue> {
        val default = AppConfig()
        return listOf(
            "ads_enabled" to default.adsEnabled,
            "ad_splash" to default.adSplash,
            "ad_reward_freeze" to default.adRewardFreeze,
            "ad_inter_nav" to default.adInterNav,
            "ad_app_open_resume" to default.adAppOpenResume,
            "ad_native_onboarding" to default.adNativeOnboarding,
            "ad_native_splash" to default.adNativeSplash,
            "require_internet" to default.requireInternet,
            "splash_min_ms" to default.splashMinMs,
            "paywall_enabled" to default.paywallEnabled,
            "paywall_after_onboarding" to default.paywallAfterOnboarding,
            "product_id_list" to default.products,
            "free_habit_limit" to default.freeHabitLimit,
        ).map { (key, fallback) ->
            val value = remote[key]
            ConfigValue(key, value ?: fallback.toString(), isRemote = value != null)
        }
    }
}
