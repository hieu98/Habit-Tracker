package com.hdt.habittracker.core.ads

import android.app.Application
import com.hdt.habittracker.core.config.AdSlot
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.FakeAnalytics
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FourNetworksTest {

    private val fakes = AdNetworkId.entries.associateWith { FakeAdNetwork(it, isReady = false) }

    private fun TestScope.manager() = AdManager(
        // Late like the real ones, all but AdMob.
        fakes.values.map { fake ->
            if (fake.name == AdNetworkId.ADMOB) {
                fake
            } else {
                object : AdNetwork by fake {
                    override val startsLate = true
                }
            }
        },
        InMemoryPreferences(),
        FakeAnalytics(),
        FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York")),
        backgroundScope,
    )

    private fun started() = fakes.filterValues { "initialize" in it.calls }.keys

    private fun only(network: AdNetworkId): AppConfig {
        fun AdSlot.only() = copy(steps = steps.filter { it.network == network })
        return AppConfig().run {
            // The native ad of the splash is always of AdMob.
            copy(adSplash = adSplash.only(), adRewardFreeze = adRewardFreeze.only(), adNativeSplash = adNativeSplash.only())
        }
    }

    private fun startsOnly(network: AdNetworkId) = runTest {
        fakes.values.forEach { it.hasFailed = true }
        val ads = manager()

        ads.prepareAppOpen(only(network), testScheduler.timeSource.markNow())
        ads.preloadReward(only(network))
        runCurrent()

        assertEquals(setOf(network), started())
    }

    @Test
    fun `only AdMob starts when it has the only steps`() = startsOnly(AdNetworkId.ADMOB)

    @Test
    fun `only Pangle starts when it has the only steps`() = startsOnly(AdNetworkId.PANGLE)

    @Test
    fun `only Mintegral starts when it has the only steps`() = startsOnly(AdNetworkId.MINTEGRAL)

    @Test
    fun `only Unity starts when it has the only steps`() = startsOnly(AdNetworkId.UNITY)

    @Test
    fun `AdMob, Pangle and Mintegral fail and Unity has the ad`() = runTest {
        for (network in AdNetworkId.entries - AdNetworkId.UNITY) fakes.getValue(network).hasFailed = true
        fakes.getValue(AdNetworkId.UNITY).isReady = true

        assertTrue(manager().prepareAppOpen(AppConfig(), testScheduler.timeSource.markNow()))
        runCurrent()
        assertEquals(listOf("video"), fakes.getValue(AdNetworkId.UNITY).preloaded.map { it.adUnit })
    }

    @Test
    fun `when all fail the app opens at once`() = runTest {
        fakes.values.forEach { it.hasFailed = true }
        val ads = manager()

        val result = backgroundScope.async { ads.prepareAppOpen(AppConfig(), testScheduler.timeSource.markNow()) }
        advanceTimeBy(1_000)

        assertTrue(currentTime < 30_000 && result.isCompleted)
        assertFalse(result.await())
    }

    @Test
    fun `the videos load one after the other, and no more after the first`() = runTest {
        val ads = manager()
        val asked = { fakes.values.flatMap { it.preloaded }.map { it.adUnit } }
        val admob = fakes.getValue(AdNetworkId.ADMOB)

        ads.preloadReward(AppConfig())
        advanceTimeBy(9_000)
        assertEquals(1, asked().size)
        assertEquals(setOf(AdNetworkId.ADMOB), started())

        // AdMob fails, Pangle has no answer, Mintegral has the video.
        admob.hasFailed = true
        fakes.getValue(AdNetworkId.MINTEGRAL).isReady = true
        advanceTimeBy(60_000)

        assertEquals(listOf("980088192", "462372"), asked().drop(1))
        assertFalse(AdNetworkId.UNITY in started())
    }
}
