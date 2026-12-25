package com.hdt.habittracker.core.config

import android.app.Application
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.AdNetworkId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SPEC-MONETIZATION 2.1. On Robolectric, because `org.json` is part of Android. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AdSlotTest {

    private val default = AppConfig().adSplash

    private val good = """{"enable": true, "network": "admob", "type": "inter", "ad_unit": "a", "timeout_ms": 5000}"""
    private val goodStep = AdStep(AdNetworkId.ADMOB, AdFormat.INTERSTITIAL, "a", 5_000)

    private fun splash(json: String) = AppConfig.from(mapOf("ad_splash" to json)).adSplash

    private fun steps(vararg items: String) = splash("""{"list_ads": [${items.joinToString()}]}""").steps

    @Test
    fun `the defaults are the ones of the spec`() {
        val splash = """
            {
              "enable": true,
              "from_session": 1,
              "min_gap_ms": 30000,
              "total_timeout_ms": 30000,
              "list_ads": [
                {"enable": true, "network": "admob", "type": "inter", "ad_unit": "ca-app-pub-3940256099942544/1033173712", "timeout_ms": 20000},
                {"enable": true, "network": "admob", "type": "app_open", "ad_unit": "ca-app-pub-3940256099942544/9257395921", "timeout_ms": 20000},
                {"enable": true, "network": "pangle", "type": "inter", "ad_unit": "980088188", "timeout_ms": 20000},
                {"enable": true, "network": "mintegral", "type": "inter", "ad_unit": "462374", "timeout_ms": 20000},
                {"enable": true, "network": "unity", "type": "inter", "ad_unit": "video", "timeout_ms": 20000}
              ]
            }
        """
        val rewardFreeze = """
            {
              "enable": true,
              "list_ads": [
                {"enable": true, "network": "admob", "type": "rewarded", "ad_unit": "ca-app-pub-3940256099942544/5224354917", "timeout_ms": 10000},
                {"enable": true, "network": "pangle", "type": "rewarded", "ad_unit": "980088192", "timeout_ms": 10000},
                {"enable": true, "network": "mintegral", "type": "rewarded", "ad_unit": "462372", "timeout_ms": 10000},
                {"enable": true, "network": "unity", "type": "rewarded", "ad_unit": "rewardedVideo", "timeout_ms": 10000}
              ]
            }
        """
        val config = AppConfig.from(mapOf("ad_splash" to splash, "ad_reward_freeze" to rewardFreeze))

        assertEquals(AppConfig(), config)
    }

    @Test
    fun `every field is read`() {
        val slot = splash(
            """{"enable": false, "from_session": 3, "min_gap_ms": 0, "total_timeout_ms": 9000, "list_ads": [$good]}""",
        )

        assertEquals(AdSlot(false, 3, 0, 9_000, listOf(goodStep)), slot)
    }

    @Test
    fun `broken JSON becomes the default`() {
        for (json in listOf("", "off", "[]", "{", """{"enable": false, "list_ads": [""")) {
            assertEquals(json, default, splash(json))
        }
    }

    @Test
    fun `a missing field becomes its own default`() {
        assertEquals(default, splash("{}"))
        assertEquals(default.copy(fromSession = 4), splash("""{"from_session": 4}"""))
        assertEquals(
            listOf(goodStep.copy(timeoutMs = 20_000)),
            steps("""{"network": "admob", "type": "inter", "ad_unit": "a"}"""),
        )
    }

    @Test
    fun `a number is accepted up to both ends of its range and not beyond`() {
        val ranges = listOf(
            Triple("from_session", 1..10, AdSlot::fromSession),
            Triple("min_gap_ms", 0..86_400_000, AdSlot::minGapMs),
            Triple("total_timeout_ms", 3_000..30_000, AdSlot::totalTimeoutMs),
        )
        for ((key, range, read) in ranges) {
            for (value in listOf(range.first, range.last)) {
                assertEquals("$key=$value", value, read(splash("""{"$key": $value}""")))
            }
            for (value in listOf(range.first - 1, range.last + 1, 99_999_999_999, 4_000.5, "\"x\"", null)) {
                assertEquals("$key=$value", default, splash("""{"$key": $value}"""))
            }
        }
        for ((value, expected) in listOf(999 to 20_000, 1_000 to 1_000, 30_000 to 30_000, 30_001 to 20_000)) {
            assertEquals(expected, steps(good.replace("5000", "$value")).single().timeoutMs)
        }
    }

    @Test
    fun `only the wrong step is left out`() {
        val wrong = listOf(
            good.replace("admob", "meta"),
            good.replace("inter", "rewarded"),
            good.replace("inter", "banner"),
            good.replace("admob", "pangle").replace("inter", "app_open"),
            good.replace("\"a\"", "\" \""),
            good.replace("\"a\"", "null"),
            """{"network": "admob", "type": "inter"}""",
            "5",
        )
        for (item in wrong) assertEquals(item, listOf(goodStep), steps(item, good))
    }

    @Test
    fun `the video for a freeze takes no interstitial`() {
        fun reward(type: String) =
            AppConfig.from(mapOf("ad_reward_freeze" to """{"list_ads": [${good.replace("inter", type)}]}"""))

        assertEquals(AppConfig(), reward("inter"))
        assertEquals(AppConfig(), reward("app_open"))
        assertEquals(
            listOf(goodStep.copy(format = AdFormat.REWARDED)),
            reward("rewarded").adRewardFreeze.steps,
        )
    }

    @Test
    fun `an empty list turns the slot off`() {
        assertEquals(emptyList<AdStep>(), steps())
    }

    @Test
    fun `nothing but wrong steps becomes the whole default`() {
        val json = """{"from_session": 5, "list_ads": [${good.replace("admob", "meta")}]}"""

        assertEquals(default, splash(json))
    }

    @Test
    fun `a disabled step is left out, also when it is the only one`() {
        val disabled = good.replace("true", "false")

        assertEquals(listOf(goodStep), steps(disabled, good))
        assertEquals(emptyList<AdStep>(), steps(disabled))
    }
}
