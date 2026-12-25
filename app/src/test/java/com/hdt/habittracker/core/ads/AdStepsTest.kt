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
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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
    fun `an ad of the first step is shown and no other step is loaded`() = runTest {
        val waited = showSplashAd(manager(), config(step("a"), step("b"), step("c", AdNetworkId.PANGLE)))

        assertEquals(0, waited)
        assertEquals(listOf("a"), admob.preloaded.map { it.adUnit })
        assertEquals(emptyList<String>(), pangle.preloaded.map { it.adUnit })
        assertEquals(listOf("a"), units())
        assertEquals(0, pangle.showCount)
    }

    private fun loaded() = admob.preloaded.map { it.adUnit }

    @Test
    fun `the second step waits while the first one is loading, up to its timeout_ms`() = runTest {
        admob.isReady = false
        val ads = manager()
        val start = testScheduler.timeSource.markNow()
        backgroundScope.launch { ads.prepareAppOpen(config(step("a"), step("b")), start) }

        advanceTimeBy(3_999)
        assertEquals(listOf("a"), loaded())
        advanceTimeBy(2)
        assertEquals(listOf("a", "b"), loaded())
    }

    @Test
    fun `the second step starts as soon as the first one fails`() = runTest {
        admob.isReady = false
        val ads = manager()
        val start = testScheduler.timeSource.markNow()
        backgroundScope.launch { ads.prepareAppOpen(config(step("a"), step("b")), start) }

        advanceTimeBy(1_000)
        assertEquals(listOf("a"), loaded())
        admob.failed += "a"
        advanceTimeBy(101)
        assertEquals(listOf("a", "b"), loaded())
    }

    /** With the defaults of the app, and an ad that gets ready [after] that many milliseconds. */
    private fun TestScope.waitForDefaultAd(after: Long): Boolean {
        admob.isReady = false
        val ads = manager()
        val start = testScheduler.timeSource.markNow()
        val isReady = backgroundScope.async { ads.prepareAppOpen(AppConfig(), start) }
        backgroundScope.launch {
            delay(after)
            admob.isReady = true
        }
        advanceTimeBy(30_001)
        return isReady.getCompleted()
    }

    @Test
    fun `by default an ad that arrives after 25 seconds is still shown`() = runTest {
        assertTrue(waitForDefaultAd(after = 25_000))
    }

    @Test
    fun `by default the splash gives up after 30 seconds`() = runTest {
        assertFalse(waitForDefaultAd(after = 31_000))
        assertEquals(skipped(AdSkipReason.TIMEOUT), analytics.events)
    }

    @Test
    fun `the app does not wait when every step fails`() = runTest {
        admob.isReady = false
        admob.hasFailed = true

        assertEquals(0, showSplashAd(manager(admob), config(step("a"), step("b"))))
        assertEquals(skipped(AdSkipReason.ERROR), analytics.events)
    }

    /** The stored config loads at once, the [new] one comes after [delayMs]. */
    private fun TestScope.prepareWithNewConfig(
        new: AppConfig,
        delayMs: Long = 1_500,
        readyAfterMs: Long = 2_000,
    ): Deferred<Boolean> {
        admob.isReady = false
        val ads = manager()
        val start = testScheduler.timeSource.markNow()
        val newConfig = backgroundScope.async {
            delay(delayMs)
            new
        }
        val isReady = backgroundScope.async {
            ads.prepareAppOpen(config(step("a", timeoutMs = 20_000)), start, newConfig = newConfig)
        }
        backgroundScope.launch {
            delay(readyAfterMs)
            admob.isReady = true
        }
        runCurrent()
        assertEquals("loads before the new config is here", listOf("a"), loaded())
        advanceTimeBy(5_000)
        return isReady
    }

    @Test
    fun `a new config that keeps the step does not load it again`() = runTest {
        val isReady = prepareWithNewConfig(config(step("b"), step("a", timeoutMs = 20_000)))

        assertTrue(isReady.getCompleted())
        assertEquals(1, loaded().count { it == "a" })
    }

    @Test
    fun `a new config that turns ads off shows nothing`() = runTest {
        val isReady = prepareWithNewConfig(AppConfig(adsEnabled = false))

        assertFalse(isReady.getCompleted())
        assertEquals(skipped(AdSkipReason.DISABLED), analytics.events)
    }

    @Test
    fun `an ad of a step that the new config has dropped is not shown`() = runTest {
        // "b" never fails and never gets ready, while "a" does.
        admob.notReady += "b"
        val isReady = prepareWithNewConfig(config(step("b", timeoutMs = 20_000)))
        advanceTimeBy(30_000)

        assertFalse(isReady.getCompleted())
    }

    @Test
    fun `an ad that is ready before the new config waits 300 ms for it at most`() = runTest {
        val isReady = prepareWithNewConfig(AppConfig(adsEnabled = false), delayMs = 3_000, readyAfterMs = 1_000)

        assertTrue(isReady.getCompleted())
    }

    /** 1.1 steps 5 and 6: the loader goes on by the new list, and still one load at a time. */
    @Test
    fun `a step that the new config drops while the loader is paused is never loaded`() = runTest {
        admob.notReady += listOf("a", "b", "c")
        val ads = manager()
        val start = testScheduler.timeSource.markNow()
        val newConfig = backgroundScope.async {
            delay(1_050)
            config(step("c"))
        }
        backgroundScope.launch {
            ads.prepareAppOpen(config(step("a"), step("b")), start, newConfig = newConfig)
        }
        // "a" is there 200 ms before the new config, so the splash still waits for it.
        backgroundScope.launch {
            delay(850)
            admob.notReady -= "a"
        }

        advanceTimeBy(3_000)

        assertEquals(listOf("a", "c"), loaded())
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
            30_000,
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
    fun `the splash uses the fetch of the start of the process`() = runTest {
        val remote = Remote(stored = emptyMap(), fetched = emptyMap())
        val config = ConfigRepository(remote, InMemoryPreferences(), isDebug = true)

        config.startFetch(backgroundScope)
        runCurrent()

        assertEquals("the fetch has started", 1, remote.fetchCount)
        config.load(noMonetization = null)
        assertEquals("the splash uses that fetch", 1, remote.fetchCount)
        assertEquals(500, currentTime)
        config.load(noMonetization = null)
        assertEquals("the next start has its own", 2, remote.fetchCount)
    }

    /** Like the splash: the stored config at once, the new one after the fetch. */
    private suspend fun TestScope.prepare(ads: AdManager, config: ConfigRepository): Boolean {
        val stored = config.stored()
        val newConfig = backgroundScope.async {
            config.load(noMonetization = null)
            config.current()
        }
        return ads.prepareAppOpen(stored, testScheduler.timeSource.markNow(), newConfig = newConfig)
    }

    @Test
    fun `stored ads_enabled off starts no SDK, but the new config can still turn ads on`() = runTest {
        val config = ConfigRepository(Remote(adsOff, emptyMap()), InMemoryPreferences(), isDebug = true)

        assertTrue(prepare(manager(), config))
        assertEquals(listOf("initialize", "preload"), admob.calls)
        assertEquals("not before the new config", 500, currentTime)
    }

    @Test
    fun `ads_enabled turned off in this start shows nothing and loads no more`() = runTest {
        val config = ConfigRepository(Remote(emptyMap(), adsOff), InMemoryPreferences(), isDebug = true)
        val ads = manager()
        admob.isReady = false

        assertFalse(prepare(ads, config))
        ads.preloadReward(config.current())
        runCurrent()

        assertEquals(listOf("initialize", "preload"), admob.calls)
        assertEquals(
            listOf(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, AdSkipReason.DISABLED)),
            analytics.events,
        )
    }
}
