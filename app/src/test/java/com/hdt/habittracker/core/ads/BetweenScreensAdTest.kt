package com.hdt.habittracker.core.ads

import android.app.Activity
import android.app.Application
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.PlusStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

/** Sections 3.7 to 3.10 with a fake network. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class BetweenScreensAdTest {

    private val clock = FakeClock(Instant.parse("2027-01-06T12:00:00Z"), ZoneOffset.UTC)
    private val network = FakeAdNetwork()
    private val config = AppConfig()
    private val activity: Activity by lazy { Robolectric.buildActivity(Activity::class.java).get() }

    /** Paused, as it is while an ad covers it. */
    private val resumed = MutableStateFlow(false)

    private fun test(body: suspend TestScope.(AdManager) -> Unit) = runTest(UnconfinedTestDispatcher()) {
        val scope = CoroutineScope(coroutineContext + Job())
        body(AdManager(listOf(network), InMemoryPreferences(), FakeAnalytics(), clock, scope))
        scope.cancel()
    }

    private fun TestScope.navigate(ads: AdManager, by: AppConfig = config) {
        backgroundScope.launch { ads.showBetweenScreens(activity, resumed) { by } }
        runCurrent()
    }

    private fun TestScope.comeBack(
        ads: AdManager,
        isInApp: Boolean = true,
        isCovered: Boolean = false,
        by: AppConfig = config,
    ) {
        backgroundScope.launch { ads.onForeground(activity, resumed, isInApp, isCovered) { by } }
        runCurrent()
    }

    private fun TestScope.leaveAndComeBack(ads: AdManager, isInApp: Boolean = true, isCovered: Boolean = false) {
        ads.onBackground()
        comeBack(ads, isInApp, isCovered)
    }

    private fun TestScope.close() {
        network.finish()
        runCurrent()
        advance(2)
    }

    private fun advance(seconds: Long) {
        clock.now = clock.now.plusSeconds(seconds)
    }

    @Test
    fun `an interstitial needs 30 seconds since the last one`() = test { ads ->
        navigate(ads)
        assertEquals(1, network.showCount)
        close()

        advance(27)
        navigate(ads)
        assertEquals(1, network.showCount)
        assertFalse(ads.isAdOpen.value)

        advance(1)
        navigate(ads)
        assertEquals(2, network.showCount)
    }

    @Test
    fun `an app open ad counts for the next interstitial`() = test { ads ->
        leaveAndComeBack(ads)
        assertEquals(AdFormat.APP_OPEN, network.shown.single().format)
        close()

        navigate(ads)

        assertEquals(1, network.showCount)
    }

    @Test
    fun `the splash ad counts for the next interstitial`() = test { ads ->
        val start = testScheduler.timeSource.markNow()
        assertTrue(ads.prepareAppOpen(config, start))
        backgroundScope.launch { ads.showAppOpen(activity, resumed, start) }
        runCurrent()
        assertEquals(1, network.showCount)
        close()

        advance(27)
        navigate(ads)
        assertEquals(1, network.showCount)

        advance(1)
        navigate(ads)
        assertEquals(2, network.showCount)
    }

    @Test
    fun `an ad that is not loaded is not waited for`()= test { ads ->
        network.isReady = false

        navigate(ads)

        assertEquals(0, network.showCount)
        assertFalse(ads.isAdOpen.value)
    }

    @Test
    fun `no app open ad on the splash, the onboarding or under a paywall`() = test { ads ->
        leaveAndComeBack(ads, isInApp = false)
        leaveAndComeBack(ads, isCovered = true)

        assertEquals(0, network.showCount)
    }

    @Test
    fun `the return from a screen that the app opened is skipped once`() = test { ads ->
        ads.onOtherScreenOpened()
        leaveAndComeBack(ads)
        assertEquals(0, network.showCount)

        leaveAndComeBack(ads)
        assertEquals(1, network.showCount)
    }

    @Test
    fun `a screen that did not send the app away skips nothing`() = test { ads ->
        ads.onOtherScreenOpened()
        ads.onActivityResumed()
        leaveAndComeBack(ads)

        assertEquals(1, network.showCount)
    }

    @Test
    fun `a click on an ad skips the next return`() = test { ads ->
        navigate(ads)
        network.listener.onClicked()
        close()
        advance(60)

        leaveAndComeBack(ads)

        assertEquals(1, network.showCount)
    }

    @Test
    fun `no second ad on top of an open one`() = test { ads ->
        navigate(ads)

        leaveAndComeBack(ads)

        assertEquals(1, network.showCount)
    }

    @Test
    fun `a start without a way to the background is no return`() = test { ads ->
        comeBack(ads)

        assertEquals(0, network.showCount)
    }

    @Test
    fun `the native ad has a frame while it loads and is destroyed at the end`() = test { ads ->
        ads.loadNative(config)
        runCurrent()
        val ready = ads.nativeAd.value as NativeSlot.Ready

        ads.closeNative(config)

        assertEquals(NativeSlot.Hidden, ads.nativeAd.value)
        assertTrue((ready.content as FakeNativeContent).isDestroyed)
    }

    @Test
    fun `the frame of the native ad goes away after 15 seconds`() = test { ads ->
        network.isReady = false
        ads.loadNative(config)
        runCurrent()
        assertEquals(NativeSlot.Loading, ads.nativeAd.value)

        testScheduler.advanceTimeBy(15_001)

        assertEquals(NativeSlot.Hidden, ads.nativeAd.value)
    }

    @Test
    fun `Plus loads and shows none of the three`() = test { _ ->
        val scope = CoroutineScope(coroutineContext + Job())
        val billing = PlusBilling()
        val ads = AdManager(listOf(network), InMemoryPreferences(), FakeAnalytics(), clock, scope, billing)
        assertNothing(ads, config)
        scope.cancel()
    }

    @Test
    fun `buying Plus drops the ads that are held, and they load again after Plus has ended`() = test { _ ->
        val scope = CoroutineScope(coroutineContext + Job())
        val plus = MutableStateFlow<PlusStatus>(PlusStatus.Free)
        val billing = object : BillingRepository by PlusBilling() {
            override val plusStatus = plus
        }
        val ads = AdManager(listOf(network), InMemoryPreferences(), FakeAnalytics(), clock, scope, billing)
        ads.preloadReward(config).join()
        ads.preloadBetweenScreens(config)
        ads.loadNative(config)
        runCurrent()
        val held = network.preloaded.toSet()
        assertEquals(
            setOf(AdFormat.REWARDED, AdFormat.INTERSTITIAL, AdFormat.APP_OPEN, AdFormat.NATIVE),
            held.map { it.format }.toSet(),
        )

        plus.value = PlusStatus.Active("plus_yearly", LocalDate.EPOCH, null)
        runCurrent()

        assertEquals(held, network.dropped.toSet())
        assertEquals(NativeSlot.Hidden, ads.nativeAd.value)
        navigate(ads)
        leaveAndComeBack(ads)
        assertEquals(0, network.showCount)

        plus.value = PlusStatus.Free
        network.preloaded.clear()
        ads.preloadBetweenScreens(config)
        assertEquals(2, network.preloaded.size)
        scope.cancel()
    }

    @Test
    fun `ads turned off, also by no_monetization, load and show none of the three`() = test { ads ->
        // no_monetization turns adsEnabled off in ConfigRepository.
        assertNothing(ads, AppConfig(adsEnabled = false))
    }

    private suspend fun TestScope.assertNothing(ads: AdManager, by: AppConfig) {
        ads.preloadBetweenScreens(by)
        ads.loadNative(by)
        navigate(ads, by)
        ads.onBackground()
        comeBack(ads, by = by)

        assertEquals(emptyList<AdSource>(), network.preloaded)
        assertEquals(0, network.showCount)
        assertEquals(NativeSlot.Hidden, ads.nativeAd.value)
    }
}
