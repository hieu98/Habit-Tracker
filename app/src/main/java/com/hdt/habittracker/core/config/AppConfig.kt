package com.hdt.habittracker.core.config

import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.PlusPlan

/** Checked Remote Config values. The defaults and ranges are in SPEC-MONETIZATION section 2. */
data class AppConfig(
    val adsEnabled: Boolean = true,
    val adSplash: AdSlot = DefaultSplashSlot,
    val adRewardFreeze: AdSlot = DefaultRewardFreezeSlot,
    /** Only without a network. */
    val splashMinMs: Int = 2_000,
    val paywallEnabled: Boolean = true,
    val paywallAfterOnboarding: Boolean = true,
    /** Never empty. */
    val paywallPlans: List<PlusPlan> = listOf(PlusPlan.YEARLY, PlusPlan.MONTHLY),
    val freeHabitLimit: Int = 5,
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
                paywallPlans = values["paywall_plans"]?.toEntries<PlusPlan>()
                    ?.ifEmpty { null }
                    ?: default.paywallPlans,
                freeHabitLimit = int("free_habit_limit", default.freeHabitLimit, 1..50),
            )
        }
    }
}

/** "yearly,monthly" to entries. Unknown names and repeats are dropped. */
private inline fun <reified T : Enum<T>> String.toEntries(): List<T> = split(",")
    .mapNotNull { name -> enumValues<T>().find { it.name.equals(name.trim(), ignoreCase = true) } }
    .distinct()
