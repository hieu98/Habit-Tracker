package com.hdt.habittracker.core.config

import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.ProductOffer

/** Checked Remote Config values. The defaults and ranges are in SPEC-MONETIZATION section 2. */
data class AppConfig(
    val adsEnabled: Boolean = true,
    val adSplash: AdSlot = DefaultSplashSlot,
    val adRewardFreeze: AdSlot = DefaultRewardFreezeSlot,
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

            return AppConfig(
                adsEnabled = boolean("ads_enabled", default.adsEnabled),
                adSplash = values["ad_splash"]
                    ?.toAdSlot(default.adSplash, setOf(AdFormat.INTERSTITIAL, AdFormat.APP_OPEN))
                    ?: default.adSplash,
                adRewardFreeze = values["ad_reward_freeze"]
                    ?.toAdSlot(default.adRewardFreeze, setOf(AdFormat.REWARDED))
                    ?: default.adRewardFreeze,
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
