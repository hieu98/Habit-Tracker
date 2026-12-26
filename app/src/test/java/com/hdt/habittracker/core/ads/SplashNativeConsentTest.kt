package com.hdt.habittracker.core.ads

import android.app.Application
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.FakeAnalytics
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SplashNativeConsentTest {

    @Test
    fun `consent refused before the network came back loads no native ad`() = runTest {
        val network = FakeAdNetwork(hasSplashNative = true)
        val config = AppConfig()
        network.notReady += config.adSplash.steps.map { it.adUnit }
        val ads = AdManager(
            listOf(network),
            InMemoryPreferences(),
            FakeAnalytics(),
            FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York")),
            backgroundScope,
        )
        ads.holdSplashNative(config)
        ads.hasConsent = false

        backgroundScope.launch {
            ads.prepareAppOpen(config, testScheduler.timeSource.markNow(), isAgain = true)
        }
        runCurrent()

        assertEquals(NativeSlot.Hidden, ads.splashNativeAd.value)
        assertTrue(network.preloaded.none { it.format == AdFormat.NATIVE })
    }
}
