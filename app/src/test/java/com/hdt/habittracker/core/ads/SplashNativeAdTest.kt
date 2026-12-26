package com.hdt.habittracker.core.ads

import android.app.Application
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.core.config.DefaultNativeSplashSlot
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.FakeAnalytics
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SPEC-MONETIZATION 3.11: the splash waits for the native ad and the interstitial. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SplashNativeAdTest {

    private val network = FakeAdNetwork(hasSplashNative = true)
    private val config = AppConfig()
    private val interstitials = config.adSplash.steps.map { it.adUnit }
    private val natives = config.adNativeSplash.steps.map { it.adUnit }

    private fun TestScope.ads() = AdManager(
        listOf(network),
        InMemoryPreferences(),
        FakeAnalytics(),
        FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York")),
        backgroundScope,
    )

    private fun TestScope.prepare(ads: AdManager, by: AppConfig = config) =
        backgroundScope.async { ads.prepareAppOpen(by, testScheduler.timeSource.markNow()) }
            .also { runCurrent() }

    @Test
    fun `a wrong value of ad_native_splash is the default`() {
        // Every step is wrong, so nothing of this value is used, the good type_layout neither.
        val wrong = """{"min_show_ms": 9000, "type_layout": "medium_media_left",
            "list_ads": [{"network": "admob", "type": "inter", "ad_unit": "x"}]}"""
        assertEquals(DefaultNativeSplashSlot, AppConfig.from(mapOf("ad_native_splash" to "{")).adNativeSplash)
        assertEquals(DefaultNativeSplashSlot, AppConfig.from(mapOf("ad_native_splash" to wrong)).adNativeSplash)
        assertEquals(1_000, DefaultNativeSplashSlot.minShowMs)
        assertTrue(natives.first().endsWith("/2247696110"))
    }

    @Test
    fun `a right value of ad_native_splash is read`() {
        val json = """{"min_show_ms": 0, "list_ads": [
            {"network": "admob", "type": "native", "ad_unit": "x", "timeout_ms": 2000}]}"""
        val slot = AppConfig.from(mapOf("ad_native_splash" to json)).adNativeSplash

        assertEquals(0, slot.minShowMs)
        assertEquals(listOf("x"), slot.steps.map { it.adUnit })
        assertEquals(listOf(AdFormat.NATIVE), slot.steps.map { it.format })
    }

    @Test
    fun `the native ad first, the splash still waits for the interstitial`() = runTest {
        network.notReady += interstitials
        val ads = ads()
        val result = prepare(ads)
        advanceTimeBy(5.seconds)
        assertTrue(ads.splashNativeAd.value is NativeSlot.Ready)
        assertFalse(result.isCompleted)

        network.notReady.clear()
        advanceTimeBy(200.milliseconds)
        assertTrue(result.await())
    }

    @Test
    fun `the interstitial first, the splash still waits for the native ad and then min_show_ms`() = runTest {
        network.notReady += natives
        val ads = ads()
        val result = prepare(ads)
        advanceTimeBy(5.seconds)
        assertFalse(result.isCompleted)

        network.notReady.clear()
        advanceTimeBy(200.milliseconds)
        assertTrue(ads.splashNativeAd.value is NativeSlot.Ready)
        advanceTimeBy(800.milliseconds)
        assertFalse("not yet 1000 ms on the screen", result.isCompleted)
        advanceTimeBy(200.milliseconds)
        assertTrue(result.await())
    }

    @Test
    fun `both at once, the interstitial waits min_show_ms`() = runTest {
        val result = prepare(ads())
        advanceTimeBy(999.milliseconds)
        assertFalse(result.isCompleted)
        advanceTimeBy(2.milliseconds)
        assertTrue(result.await())
    }

    @Test
    fun `a native ad that fails is not waited for`() = runTest {
        network.failed += natives
        val ads = ads()

        assertTrue(prepare(ads).await())
        assertEquals(0, currentTime)
        assertEquals(NativeSlot.Hidden, ads.splashNativeAd.value)
    }

    @Test
    fun `an interstitial that fails still lets the native ad arrive`() = runTest {
        network.failed += interstitials
        network.notReady += natives
        val result = prepare(ads())
        advanceTimeBy(3.seconds)
        assertFalse(result.isCompleted)

        network.notReady.clear()
        advanceTimeBy(200.milliseconds)
        assertFalse(result.await())
    }

    @Test
    fun `both fail, nothing to wait for`() = runTest {
        network.failed += interstitials + natives

        assertFalse(prepare(ads()).await())
        assertEquals(0, currentTime)
    }

    @Test
    fun `a native ad that hangs ends at total_timeout_ms, with the interstitial`() = runTest {
        network.notReady += natives
        val slot = config.adSplash.copy(totalTimeoutMs = 5_000)
        val result = prepare(ads(), config.copy(adSplash = slot))
        advanceTimeBy(4_900.milliseconds)
        assertFalse(result.isCompleted)
        advanceTimeBy(200.milliseconds)
        assertTrue(result.await())
    }

    @Test
    fun `an interstitial that hangs ends at total_timeout_ms without one`() = runTest {
        network.notReady += interstitials
        val result = prepare(ads())
        advanceTimeBy(30_100.milliseconds)
        assertFalse(result.await())
    }

    @Test
    fun `a start without ads loads no native ad and does not wait`() = runTest {
        val ads = ads()
        val off = config.copy(adSplash = config.adSplash.copy(fromSession = 2))

        assertFalse(prepare(ads, off).await())
        assertEquals(0, currentTime)
        assertEquals(NativeSlot.Hidden, ads.splashNativeAd.value)
        assertTrue(network.preloaded.none { it.format == AdFormat.NATIVE })
    }

    @Test
    fun `a new config does not bring a native ad that the stored config had off`() = runTest {
        network.notReady += interstitials
        val ads = ads()
        val off = config.copy(adNativeSplash = config.adNativeSplash.copy(isEnabled = false))
        val newConfig = CompletableDeferred<AppConfig>()
        backgroundScope.async {
            ads.prepareAppOpen(off, testScheduler.timeSource.markNow(), newConfig = newConfig)
        }
        runCurrent()

        newConfig.complete(config)
        advanceTimeBy(1.seconds)

        assertEquals(NativeSlot.Hidden, ads.splashNativeAd.value)
    }

    @Test
    fun `a new config does not load again a native ad that has failed`() = runTest {
        network.notReady += interstitials
        network.failed += natives
        val ads = ads()
        val newConfig = CompletableDeferred<AppConfig>()
        backgroundScope.async {
            ads.prepareAppOpen(config, testScheduler.timeSource.markNow(), newConfig = newConfig)
        }
        runCurrent()
        val seen = mutableListOf<NativeSlot>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            ads.splashNativeAd.collect { seen += it }
        }

        newConfig.complete(config)
        advanceTimeBy(1.seconds)

        assertEquals("the place must not come back", listOf(NativeSlot.Hidden), seen)
    }

    private fun TestScope.prepareWith(ads: AdManager, newConfig: CompletableDeferred<AppConfig>) =
        backgroundScope.async {
            ads.prepareAppOpen(config, testScheduler.timeSource.markNow(), newConfig = newConfig)
        }.also { runCurrent() }

    @Test
    fun `ads turned off by a new config while the native ad loads, nothing is shown`() = runTest {
        network.notReady += natives
        val ads = ads()
        val newConfig = CompletableDeferred<AppConfig>()
        val result = prepareWith(ads, newConfig)
        advanceTimeBy(1.seconds)

        newConfig.complete(config.copy(adsEnabled = false))
        advanceTimeBy(200.milliseconds)

        assertEquals(NativeSlot.Hidden, ads.splashNativeAd.value)
        assertTrue("nothing left to wait for", result.isCompleted)
        assertFalse(result.await())
    }

    @Test
    fun `ads turned off by a new config during min_show_ms, nothing is shown`() = runTest {
        val ads = ads()
        val newConfig = CompletableDeferred<AppConfig>()
        val result = prepareWith(ads, newConfig)
        advanceTimeBy(500.milliseconds)

        newConfig.complete(config.copy(adsEnabled = false))
        advanceTimeBy(200.milliseconds)

        assertEquals(NativeSlot.Hidden, ads.splashNativeAd.value)
        assertTrue("nothing left to wait for", result.isCompleted)
        assertFalse(result.await())
    }

    @Test
    fun `the native ad turned off by a new config while it loads, only the interstitial counts`() =
        runTest {
            network.notReady += natives
            val ads = ads()
            val newConfig = CompletableDeferred<AppConfig>()
            val result = prepareWith(ads, newConfig)
            advanceTimeBy(1.seconds)

            val off = config.adNativeSplash.copy(isEnabled = false)
            newConfig.complete(config.copy(adNativeSplash = off))
            advanceTimeBy(200.milliseconds)

            assertEquals(NativeSlot.Hidden, ads.splashNativeAd.value)
            assertTrue("no native ad to wait for", result.isCompleted)
            assertTrue(result.await())
        }

    @Test
    fun `the held interstitial is gone from a new config while the native ad loads, it is not shown`() =
        runTest {
            network.notReady += natives
            network.failed += "new"
            val newConfig = CompletableDeferred<AppConfig>()
            val result = prepareWith(ads(), newConfig)
            advanceTimeBy(1.seconds)

            val step = config.adSplash.steps.first().copy(adUnit = "new")
            newConfig.complete(config.copy(adSplash = config.adSplash.copy(steps = listOf(step))))
            advanceTimeBy(200.milliseconds)
            network.notReady.clear()
            advanceTimeBy(2.seconds)

            assertFalse(result.await())
        }

    @Test
    fun `min_show_ms of a new config counts when it comes while the native ad loads`() = runTest {
        network.notReady += natives
        val newConfig = CompletableDeferred<AppConfig>()
        val result = prepareWith(ads(), newConfig)
        advanceTimeBy(1.seconds)
        newConfig.complete(config.copy(adNativeSplash = config.adNativeSplash.copy(minShowMs = 3_000)))
        advanceTimeBy(1.seconds)

        network.notReady.clear()
        advanceTimeBy(200.milliseconds)
        advanceTimeBy(2.seconds)
        assertFalse("not yet 3000 ms on the screen", result.isCompleted)
        advanceTimeBy(1.seconds)
        assertTrue(result.await())
    }

    @Test
    fun `a tap on the native ad means no interstitial`() = runTest {
        var listener: AdListener? = null
        val tapped = object : AdNetwork by network {
            override suspend fun takeNative(ad: AdSource, listener_: AdListener): NativeContent {
                listener = listener_
                return FakeNativeContent()
            }
        }
        val ads = AdManager(
            listOf(tapped),
            InMemoryPreferences(),
            FakeAnalytics(),
            FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York")),
            backgroundScope,
        )
        val result = prepare(ads)

        checkNotNull(listener).onClicked()
        runCurrent()

        assertFalse(result.await())
        assertTrue(ads.isSplashNativeClicked)
    }
}
