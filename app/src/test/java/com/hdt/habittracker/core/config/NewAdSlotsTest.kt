package com.hdt.habittracker.core.config

import android.app.Application
import com.hdt.habittracker.domain.AdFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The three keys of section 3.10. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class NewAdSlotsTest {

    @Test
    fun `the defaults follow the spec`() {
        val config = AppConfig.from(emptyMap())

        assertEquals(30_000, config.adInterNav.minGapMs)
        assertEquals(4, config.adInterNav.steps.size)
        assertEquals(0, config.adAppOpenResume.minGapMs)
        assertEquals(listOf(AdFormat.APP_OPEN), config.adAppOpenResume.steps.map { it.format })
        assertEquals(listOf(15_000, 15_000), config.adNativeOnboarding.steps.map { it.timeoutMs })
    }

    @Test
    fun `broken JSON and a wrong type give the default`() {
        val wrong = """{"list_ads": [{"network": "admob", "type": "rewarded", "ad_unit": "x"}]}"""
        val config = AppConfig.from(
            mapOf("ad_inter_nav" to "{", "ad_app_open_resume" to wrong, "ad_native_onboarding" to wrong),
        )

        assertEquals(AppConfig(), config)
    }

    @Test
    fun `valid JSON is read`() {
        fun json(type: String) =
            """{"min_gap_ms": 5000, "list_ads": [{"network": "admob", "type": "$type", "ad_unit": "x"}]}"""
        val config = AppConfig.from(
            mapOf(
                "ad_inter_nav" to json("inter"),
                "ad_app_open_resume" to json("app_open"),
                "ad_native_onboarding" to json("native"),
            ),
        )

        val slots = listOf(config.adInterNav, config.adAppOpenResume, config.adNativeOnboarding)
        assertEquals(listOf(5000, 5000, 5000), slots.map { it.minGapMs })
        assertEquals(
            listOf(AdFormat.INTERSTITIAL, AdFormat.APP_OPEN, AdFormat.NATIVE),
            slots.map { it.steps.single().format },
        )
    }

    @Test
    fun `only AdMob has native ads`() {
        val config = AppConfig.from(
            mapOf("ad_native_onboarding" to """{"list_ads": [{"network": "pangle", "type": "native", "ad_unit": "x"}]}"""),
        )

        assertEquals(DefaultNativeOnboardingSlot, config.adNativeOnboarding)
    }
}
