package com.hdt.habittracker.core.ads

import android.app.Activity
import android.app.Application
import com.hdt.habittracker.core.config.AdSlot
import com.hdt.habittracker.core.config.AdStep
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.FakeAnalytics
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PangleStepsTest {

    private val admob = FakeAdNetwork()
    private val pangle = FakeAdNetwork(AdNetworkId.PANGLE)
    private val latePangle = object : AdNetwork by pangle {
        override val startsLate = true
    }

    private fun TestScope.manager() = AdManager(
        listOf(admob, latePangle),
        InMemoryPreferences(),
        FakeAnalytics(),
        FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York")),
        backgroundScope,
    )

    private val admobStep = AdStep(AdNetworkId.ADMOB, AdFormat.INTERSTITIAL, "a", 4_000)
    private val pangleStep = AdStep(AdNetworkId.PANGLE, AdFormat.INTERSTITIAL, "p", 4_000)
    private val pangleReward = AdStep(AdNetworkId.PANGLE, AdFormat.REWARDED, "r", 4_000)

    private val config = AppConfig(
        adSplash = AdSlot(steps = listOf(admobStep, pangleStep)),
        adRewardFreeze = AdSlot(steps = listOf(pangleReward)),
    )

    @Test
    fun `a late SDK does not start when the first step has the ad, only after the splash`() = runTest {
        val ads = manager()

        assertTrue(ads.prepareAppOpen(config, testScheduler.timeSource.markNow()))
        runCurrent()
        assertEquals(emptyList<String>(), pangle.calls)

        ads.preloadReward(config)
        runCurrent()
        assertEquals(listOf("initialize", "preload"), pangle.calls)
    }

    @Test
    fun `a late SDK starts when its step has its turn`() = runTest {
        admob.isReady = false
        val ads = manager()
        val start = testScheduler.timeSource.markNow()
        backgroundScope.launch { ads.prepareAppOpen(config, start) }

        advanceTimeBy(3_999)
        assertEquals(emptyList<String>(), pangle.calls)

        admob.hasFailed = true
        advanceTimeBy(2)
        assertEquals(listOf("initialize", "preload"), pangle.calls)
    }

    @Test
    fun `an ad is kept until it is taken`() = runTest {
        var loads = 0
        val kept = KeptAd(backgroundScope, testScheduler.timeSource) { ++loads }

        kept.start()
        kept.start()
        runCurrent()

        assertTrue(kept.isReady())
        assertEquals(1, kept.take())
        assertNull(kept.take())
    }

    @Test
    fun `a failed load is tried again after 30 and 60 seconds and then no more`() = runTest {
        var loads = 0
        val kept = KeptAd<Int>(backgroundScope, testScheduler.timeSource) {
            loads++
            error("no fill")
        }

        kept.start()
        runCurrent()
        assertEquals(1, loads)
        assertTrue(kept.hasFailed)
        advanceTimeBy(30_001)
        assertEquals(2, loads)
        advanceTimeBy(60_000)
        assertEquals(3, loads)
        advanceTimeBy(600_000)
        kept.start()
        runCurrent()
        assertEquals(3, loads)
    }

    /** SPEC-MONETIZATION 3.3: no more loads only until the next start of the app. */
    @Test
    fun `a new start of the app asks again for an ad that failed`() = runTest {
        admob.hasFailed = true
        admob.isReady = false
        var hasAd = false
        val network = object : KeptAdNetwork(backgroundScope) {
            override val name = AdNetworkId.PANGLE
            override suspend fun initialize() = Unit
            override fun request(ad: AdSource, continuation: CancellableContinuation<Any>) =
                if (hasAd) continuation.loaded(ad, "ad") else continuation.failed(ad, "40060")

            override fun display(
                loaded: Any,
                activity: Activity,
                listener: AdListener,
                finish: (AdResult) -> Unit,
            ) = Unit
        }
        val ads = AdManager(
            listOf(admob, network),
            InMemoryPreferences(),
            FakeAnalytics(),
            FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York")),
            backgroundScope,
        )
        assertFalse(ads.prepareAppOpen(config, testScheduler.timeSource.markNow()))

        hasAd = true

        assertTrue(ads.prepareAppOpen(config, testScheduler.timeSource.markNow()))
    }

    /** SPEC-MONETIZATION 1.1: Plus was bought. */
    @Test
    fun `an ad that is dropped is gone, and its preload can begin again`() = runTest {
        var loads = 0
        val network = object : KeptAdNetwork(backgroundScope) {
            override val name = AdNetworkId.PANGLE
            override suspend fun initialize() = Unit
            override fun request(ad: AdSource, continuation: CancellableContinuation<Any>) {
                loads++
                continuation.loaded(ad, "ad")
            }

            override fun display(
                loaded: Any,
                activity: Activity,
                listener: AdListener,
                finish: (AdResult) -> Unit,
            ) = Unit
        }
        val ad = AdSource("nav", AdFormat.INTERSTITIAL, "980088188")
        network.preload(ad)
        runCurrent()
        assertTrue(network.isReady(ad))

        network.drop(ad)
        runCurrent()
        assertFalse(network.isReady(ad))
        assertEquals(1, loads)

        network.preload(ad)
        runCurrent()
        assertTrue(network.isReady(ad))
    }

    @Test
    fun `an ad that expired is loaded again`() = runTest {
        var loads = 0
        val kept = KeptAd(backgroundScope, testScheduler.timeSource) { ++loads }
        kept.start()
        runCurrent()

        delay(1.hours)

        kept.isReady()
        runCurrent()
        assertEquals(2, kept.take())
    }
}
