package com.hdt.habittracker.core.config

import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.ProductOffer

/** Checked Remote Config values. The defaults and ranges are in SPEC-MONETIZATION section 2. */
data class AppConfig(
    val adsEnabled: Boolean = true,
    val adSplash: AdSlot = DefaultSplashSlot,
    val adRewardFreeze: AdSlot = DefaultRewardFreezeSlot,
    val adInterNav: AdSlot = DefaultInterNavSlot,
    val adAppOpenResume: AdSlot = DefaultAppOpenResumeSlot,
    val adNativeOnboarding: AdSlot = DefaultNativeOnboardingSlot,
    val adNativeSplash: AdSlot = DefaultNativeSplashSlot,
    /** Only without a network. */
    val splashMinMs: Int = 2_000,
    val paywallEnabled: Boolean = true,
    val paywallAfterOnboarding: Boolean = true,
    /** `product_id_list`. Never empty, the first one is picked at first. */
    val products: List<ProductOffer> = DefaultProducts,
    val freeHabitLimit: Int = 5,
    /** Blocks the app without a network, see SPEC-MONETIZATION section 1.3. */
    val requireInternet: Boolean = true,
) {
    companion object {
        /** [values] by key. A missing or invalid value becomes the default. */
        fun from(values: Map<String, String>): AppConfig {
            val default = AppConfig()

            fun boolean(key: String, default: Boolean) =
                values[key]?.trim()?.lowercase()?.toBooleanStrictOrNull() ?: default

            fun int(key: String, default: Int, range: IntRange) =
                values[key]?.trim()?.toIntOrNull()?.takeIf { it in range } ?: default

            fun slot(key: String, default: AdSlot, vararg allowed: AdFormat) =
                values[key]?.toAdSlot(default, allowed.toSet()) ?: default

            return AppConfig(
                adsEnabled = boolean("ads_enabled", default.adsEnabled),
                adSplash = slot("ad_splash", default.adSplash, AdFormat.INTERSTITIAL, AdFormat.APP_OPEN),
                adRewardFreeze = slot("ad_reward_freeze", default.adRewardFreeze, AdFormat.REWARDED),
                adInterNav = slot("ad_inter_nav", default.adInterNav, AdFormat.INTERSTITIAL),
                adAppOpenResume = slot("ad_app_open_resume", default.adAppOpenResume, AdFormat.APP_OPEN),
                adNativeOnboarding = slot("ad_native_onboarding", default.adNativeOnboarding, AdFormat.NATIVE),
                adNativeSplash = slot("ad_native_splash", default.adNativeSplash, AdFormat.NATIVE),
                splashMinMs = int("splash_min_ms", default.splashMinMs, 0..5_000),
                paywallEnabled = boolean("paywall_enabled", default.paywallEnabled),
                paywallAfterOnboarding =
                    boolean("paywall_after_onboarding", default.paywallAfterOnboarding),
                products = values["product_id_list"]?.toProducts() ?: default.products,
                freeHabitLimit = int("free_habit_limit", default.freeHabitLimit, 1..50),
                requireInternet = boolean("require_internet", default.requireInternet),
            )
        }
    }
}
