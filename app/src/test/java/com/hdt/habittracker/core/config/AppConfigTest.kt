package com.hdt.habittracker.core.config

import com.hdt.habittracker.domain.PlusPlan
import org.junit.Assert.assertEquals
import org.junit.Test

/** SPEC-MONETIZATION section 2. */
class AppConfigTest {

    private val defaults = AppConfig(
        adsEnabled = true,
        splashMinMs = 2_000,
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
                "splash_min_ms" to "1000",
                "paywall_enabled" to "false",
                "paywall_after_onboarding" to "false",
                "paywall_plans" to "weekly,yearly",
                "free_habit_limit" to "7",
            ),
        )

        val expected = AppConfig(
            adsEnabled = false,
            splashMinMs = 1_000,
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
    fun `a paywall without any known plan falls back to the default plans`() {
        assertEquals(defaults.paywallPlans, plans(""))
        assertEquals(defaults.paywallPlans, plans(" , "))
        assertEquals(defaults.paywallPlans, plans("lifetime"))
        assertEquals(listOf(PlusPlan.MONTHLY), plans("lifetime,monthly,monthly"))
    }

    private fun plans(value: String) =
        AppConfig.from(mapOf("paywall_plans" to value)).paywallPlans

    private val ranges: Map<String, Pair<IntRange, (AppConfig) -> Int>> = mapOf(
        "splash_min_ms" to (0..5_000 to AppConfig::splashMinMs),
        "free_habit_limit" to (1..50 to AppConfig::freeHabitLimit),
    )
}
