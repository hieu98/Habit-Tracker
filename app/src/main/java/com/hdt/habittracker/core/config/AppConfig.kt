package com.hdt.habittracker.core.config

import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.PlusPlan

/** Checked Remote Config values. The defaults and ranges are in SPEC-MONETIZATION section 2. */
data class AppConfig(
    val adsEnabled: Boolean = true,
    val interAppOpenEnabled: Boolean = true,
    val interAppOpenFromSession: Int = 1,
    val interMinGapSec: Int = 30,
    /** Empty when every network is turned off. */
    val adNetworkOrder: List<AdNetworkId> = listOf(AdNetworkId.ADMOB, AdNetworkId.PANGLE),
    val splashMinMs: Int = 3_000,
    val splashMaxMs: Int = 8_000,
    val rewardedFreezeEnabled: Boolean = true,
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
                interAppOpenEnabled = boolean("inter_app_open_enabled", default.interAppOpenEnabled),
                interAppOpenFromSession =
                    int("inter_app_open_from_session", default.interAppOpenFromSession, 1..10),
                interMinGapSec = int("inter_min_gap_sec", default.interMinGapSec, 0..86_400),
                adNetworkOrder =
                    values["ad_network_order"]?.toEntries<AdNetworkId>() ?: default.adNetworkOrder,
                splashMinMs = int("splash_min_ms", default.splashMinMs, 0..5_000),
                splashMaxMs = int("splash_max_ms", default.splashMaxMs, 3_000..15_000),
                rewardedFreezeEnabled =
                    boolean("rewarded_freeze_enabled", default.rewardedFreezeEnabled),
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
