package com.hdt.habittracker.core.ads

import android.app.Activity
import android.app.Application
import com.hdt.habittracker.core.config.AdSlot
import com.hdt.habittracker.core.config.AdStep
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.AdPlacement
import com.hdt.habittracker.domain.AdSkipReason
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.startConfigAndAds
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SPEC-MONETIZATION 1.1 and 3.4: when the SDKs start, and which step of the list is shown. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AdStepsTest {

    private val analytics = FakeAnalytics()
    private val admob = FakeAdNetwork()
    private val pangle = FakeAdNetwork(AdNetworkId.PANGLE)

    private fun TestScope.manager(vararg networks: AdNetwork = arrayOf(admob, pangle)) = AdManager(
        networks.toList(),
        InMemoryPreferences(),
        analytics,
        FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York")),
        backgroundScope,
    )

    private fun step(
        unit: String,
        network: AdNetworkId = AdNetworkId.ADMOB,
        format: AdFormat = AdFormat.INTERSTITIAL,
        timeoutMs: Int = 4_000,
    ) = AdStep(network, format, unit, timeoutMs)

    private fun config(vararg steps: AdStep) = AppConfig(adSplash = AdSlot(steps = steps.toList()))

    /** Returns how long the splash waited. */
    private suspend fun TestScope.showSplashAd(ads: AdManager, config: AppConfig): Long {
        val start = testScheduler.timeSource.markNow()
        if (ads.prepareAppOpen(config, start)) {
            val activity = Robolectric.buildActivity(Activity::class.java).get()
            backgroundScope.launch { ads.showAppOpen(activity, MutableStateFlow(false), start) }
            runCurrent()
        }
        return currentTime
    }

    private fun units(network: FakeAdNetwork = admob) = network.shown.map { it.adUnit }

    @Test
    fun `all steps load at once and the first one is shown`() = runTest {
        val waited = showSplashAd(manager(), config(step("a"), step("b"), step("c", AdNetworkId.PANGLE)))

        assertEquals(0, waited)
        assertEquals(listOf("a", "b"), admob.preloaded.map { it.adUnit })
        assertEquals(listOf("c"), pangle.preloaded.map { it.adUnit })
        assertEquals(listOf("a"), units())
        assertEquals(0, pangle.showCount)
    }

    @Test
    fun `a step has priority for its own timeout_ms and not longer`() = runTest {
        admob.notReady += "a"

        val waited = showSplashAd(manager(), config(step("a", timeoutMs = 4_000), step("b")))

        assertEquals(4_000, waited)
        assertEquals(listOf("b"), units())
    }

    @Test
    fun `a step that failed to load is not waited for`() = runTest {
        admob.failed += "a"

        assertEquals(0, showSplashAd(manager(), config(step("a"), step("b"))))
        assertEquals(listOf("b"), units())
    }

    @Test
    fun `an SDK that does not start is not waited for`() = runTest {
        val broken = object : AdNetwork by admob {
            override suspend fun initialize() = error("no SDK on this device")
            override suspend fun isReady(ad: AdSource) = error("not started")
        }

        assertEquals(
            0,
            showSplashAd(manager(broken, pangle), config(step("a"), step("c", AdNetworkId.PANGLE))),
        )
        assertEquals(listOf("c"), units(pangle))
    }

    private fun skipped(reason: AdSkipReason) = listOf(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, reason))

    @Test
    fun `an SDK that does not start and an ad that fails to load are logged as error`() = runTest {
        val broken = object : AdNetwork by FakeAdNetwork(isReady = false) {
            override suspend fun initialize() = error("no SDK on this device")
        }
        pangle.failed += "c"

        assertEquals(
            0,
            showSplashAd(manager(broken, pangle), config(step("a"), step("c", AdNetworkId.PANGLE))),
        )
        assertEquals(skipped(AdSkipReason.ERROR), analytics.events)
    }

    @Test
    fun `a preload that throws is logged as error`() = runTest {
        val broken = object : AdNetwork by FakeAdNetwork(isReady = false) {
            override suspend fun preload(ad: AdSource) = error("broken preloader")
        }

        assertEquals(0, showSplashAd(manager(broken), config(step("a"))))
        assertEquals(skipped(AdSkipReason.ERROR), analytics.events)
    }

    @Test
    fun `a step that runs out of time is logged as timeout, also next to a broken SDK`() = runTest {
        val broken = object : AdNetwork by FakeAdNetwork(isReady = false) {
            override suspend fun initialize() = error("no SDK on this device")
        }
        pangle.isReady = false

        assertEquals(
            4_000,
            showSplashAd(manager(broken, pangle), config(step("a"), step("c", AdNetworkId.PANGLE))),
        )
        assertEquals(skipped(AdSkipReason.TIMEOUT), analytics.events)
    }

    @Test
    fun `the splash goes on at total_timeout_ms`() = runTest {
        admob.isReady = false
        val slot = AdSlot(totalTimeoutMs = 5_000, steps = listOf(step("a", timeoutMs = 9_000), step("b")))

        assertEquals(5_000, showSplashAd(manager(), AppConfig(adSplash = slot)))
        assertEquals(
            listOf(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, AdSkipReason.TIMEOUT)),
            analytics.events,
        )
    }

    @Test
    fun `two steps with the same unit are two ads`() = runTest {
        val broken = FakeAdNetwork(reportsShown = false)

        showSplashAd(manager(broken), config(step("a"), step("a")))
        broken.finish(AdResult.Failed("broken"))
        runCurrent()

        assertEquals(2, broken.preloaded.map { it.preloadId }.distinct().size)
        assertEquals(broken.preloaded, broken.shown)
    }

    @Test
    fun `an app open ad in the first step is shown and logged as one`() = runTest {
        showSplashAd(manager(), config(step("open", format = AdFormat.APP_OPEN), step("inter")))

        assertEquals(listOf(AdFormat.APP_OPEN), admob.shown.map { it.format })
        assertEquals(
            listOf(AnalyticsEvent.AdShow(AdPlacement.APP_OPEN, AdFormat.APP_OPEN, AdNetworkId.ADMOB, 0)),
            analytics.events,
        )
    }

    @Test
    fun `a step of a network that is not in the app is left out`() = runTest {
        val steps = config(step("c", AdNetworkId.PANGLE), step("a"))

        assertEquals(0, showSplashAd(manager(admob), steps))
        assertEquals(listOf("a"), units())
    }

    @Test
    fun `without a network nothing is loaded`() = runTest {
        val isReady = manager().prepareAppOpen(
            AppConfig(),
            testScheduler.timeSource.markNow(),
            isOnline = false,
        )

        assertFalse(isReady)
        assertEquals(0, currentTime)
        assertEquals(emptyList<String>(), admob.calls)
        assertEquals(
            listOf(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, AdSkipReason.OFFLINE)),
            analytics.events,
        )
    }

    /** Values of the last start of the app, until the fetch brings [fetched]. */
    private class Remote(var stored: Map<String, String>, val fetched: Map<String, String>) : RemoteValues {
        var fetchCount = 0

        override suspend fun fetchAndActivate() {
            fetchCount++
            kotlinx.coroutines.delay(500)
            stored = fetched
        }

        override suspend fun active() = stored
    }

    private val adsOff = mapOf("ads_enabled" to "false")

    @Test
    fun `the first start of the app starts the SDK by the default config, before the splash`() = runTest {
        val remote = Remote(stored = emptyMap(), fetched = emptyMap())
        val config = ConfigRepository(remote, InMemoryPreferences(), isDebug = true)

        startConfigAndAds(backgroundScope, config, manager())
        runCurrent()

        assertEquals(listOf("initialize"), admob.calls)
        assertEquals("the fetch has started too", 1, remote.fetchCount)
        config.load(noMonetization = null)
        assertEquals("the splash uses that fetch", 1, remote.fetchCount)
        assertEquals(500, currentTime)
        config.load(noMonetization = null)
        assertEquals("the next start has its own", 2, remote.fetchCount)
    }

    @Test
    fun `stored ads_enabled off starts no SDK, but the splash can still turn ads on`() = runTest {
        val config = ConfigRepository(Remote(adsOff, emptyMap()), InMemoryPreferences(), isDebug = true)
        val ads = manager()

        startConfigAndAds(backgroundScope, config, ads)
        runCurrent()
        assertEquals(emptyList<String>(), admob.calls)

        config.load(noMonetization = null)
        assertTrue(ads.prepareAppOpen(config.current(), testScheduler.timeSource.markNow()))
        assertEquals(listOf("initialize", "preload", "preload"), admob.calls)
    }

    @Test
    fun `ads_enabled turned off in this start loads and shows nothing`() = runTest {
        val config = ConfigRepository(Remote(emptyMap(), adsOff), InMemoryPreferences(), isDebug = true)
        val ads = manager()
        startConfigAndAds(backgroundScope, config, ads)

        config.load(noMonetization = null)
        val isReady = ads.prepareAppOpen(config.current(), testScheduler.timeSource.markNow())
        ads.preloadReward(config.current())
        runCurrent()

        assertFalse(isReady)
        assertEquals(listOf("initialize"), admob.calls)
        assertEquals(
            listOf(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, AdSkipReason.DISABLED)),
            analytics.events,
        )
    }
}
