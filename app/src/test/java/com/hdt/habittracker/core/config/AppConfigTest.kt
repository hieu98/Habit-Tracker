package com.hdt.habittracker.core.config

import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.PlusPlan
import org.junit.Assert.assertEquals
import org.junit.Test

/** SPEC-MONETIZATION section 2. */
class AppConfigTest {

    private val defaults = AppConfig(
        adsEnabled = true,
        interAppOpenEnabled = true,
        interAppOpenFromSession = 1,
        interMinGapSec = 30,
        adNetworkOrder = listOf(AdNetworkId.ADMOB, AdNetworkId.PANGLE),
        splashMinMs = 3_000,
        splashMaxMs = 8_000,
        rewardedFreezeEnabled = true,
        paywallEnabled = true,
        paywallAfterOnboarding = true,
        paywallPlans = listOf(PlusPlan.YEARLY, PlusPlan.MONTHLY),
        freeHabitLimit = 5,
    )

    @Test
    fun `without remote values every key has the default of the spec`() {
        assertEquals(defaults, AppConfig.from(emptyMap()))
        assertEquals(defaults, AppConfig())
    }

    @Test
    fun `every key is read from its own remote value`() {
        val config = AppConfig.from(
            mapOf(
                "ads_enabled" to "false",
                "inter_app_open_enabled" to "false",
                "inter_app_open_from_session" to "3",
                "inter_min_gap_sec" to "60",
                "ad_network_order" to "pangle,admob",
                "splash_min_ms" to "1000",
                "splash_max_ms" to "9000",
                "rewarded_freeze_enabled" to "false",
                "paywall_enabled" to "false",
                "paywall_after_onboarding" to "false",
                "paywall_plans" to "weekly,yearly",
                "free_habit_limit" to "7",
            ),
        )

        val expected = AppConfig(
            adsEnabled = false,
            interAppOpenEnabled = false,
            interAppOpenFromSession = 3,
            interMinGapSec = 60,
            adNetworkOrder = listOf(AdNetworkId.PANGLE, AdNetworkId.ADMOB),
            splashMinMs = 1_000,
            splashMaxMs = 9_000,
            rewardedFreezeEnabled = false,
            paywallEnabled = false,
            paywallAfterOnboarding = false,
            paywallPlans = listOf(PlusPlan.WEEKLY, PlusPlan.YEARLY),
            freeHabitLimit = 7,
        )
        assertEquals(expected, config)
    }

    @Test
    fun `a value of the wrong type falls back to the default`() {
        val booleans = listOf(
            "ads_enabled",
            "inter_app_open_enabled",
            "rewarded_freeze_enabled",
            "paywall_enabled",
            "paywall_after_onboarding",
        )
        for (key in booleans) {
            for (value in listOf("", "0", "off", "{}")) {
                assertEquals("$key=$value", defaults, AppConfig.from(mapOf(key to value)))
            }
        }
        for (key in ranges.keys) {
            for (value in listOf("", "many", "true", "4.5", "99999999999")) {
                assertEquals("$key=$value", defaults, AppConfig.from(mapOf(key to value)))
            }
        }
    }

    @Test
    fun `a number is accepted up to both ends of its range and not beyond`() {
        for ((key, property) in ranges) {
            val (range, read) = property
            for (value in listOf(range.first, range.last)) {
                assertEquals("$key=$value", value, read(AppConfig.from(mapOf(key to "$value"))))
            }
            for (value in listOf(range.first - 1, range.last + 1)) {
                assertEquals("$key=$value", defaults, AppConfig.from(mapOf(key to "$value")))
            }
        }
    }

    @Test
    fun `unknown networks are ignored and a missing one is off`() {
        assertEquals(listOf(AdNetworkId.PANGLE), networks("unity, Pangle ,pangle"))
        assertEquals(emptyList<AdNetworkId>(), networks("unity"))
        assertEquals(emptyList<AdNetworkId>(), networks(""))
    }

    @Test
    fun `a paywall without any known plan falls back to the default plans`() {
        assertEquals(defaults.paywallPlans, plans(""))
        assertEquals(defaults.paywallPlans, plans(" , "))
        assertEquals(defaults.paywallPlans, plans("lifetime"))
        assertEquals(listOf(PlusPlan.MONTHLY), plans("lifetime,monthly,monthly"))
    }

    private fun networks(value: String) =
        AppConfig.from(mapOf("ad_network_order" to value)).adNetworkOrder

    private fun plans(value: String) =
        AppConfig.from(mapOf("paywall_plans" to value)).paywallPlans

    private val ranges: Map<String, Pair<IntRange, (AppConfig) -> Int>> = mapOf(
        "inter_app_open_from_session" to (1..10 to AppConfig::interAppOpenFromSession),
        "inter_min_gap_sec" to (0..86_400 to AppConfig::interMinGapSec),
        "splash_min_ms" to (0..5_000 to AppConfig::splashMinMs),
        "splash_max_ms" to (3_000..15_000 to AppConfig::splashMaxMs),
        "free_habit_limit" to (1..50 to AppConfig::freeHabitLimit),
    )
}
