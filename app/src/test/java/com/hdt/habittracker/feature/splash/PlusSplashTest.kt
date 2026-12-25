package com.hdt.habittracker.feature.splash

import android.app.Activity
import android.app.Application
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.data.MockBillingRepository
import com.hdt.habittracker.domain.AdPlacement
import com.hdt.habittracker.domain.AdSkipReason
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.CheckoutChoice
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.PlusStatus
import com.hdt.habittracker.domain.ProductOffer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A cold start of a Plus user, SPEC-MONETIZATION 1.1. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlusSplashTest {

    private val main = StandardTestDispatcher()
    private val clock = FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York"))
    private val analytics = FakeAnalytics()
    private val saved = InMemoryPreferences()

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.buyPlus() {
        val store = MockBillingRepository(saved, clock, backgroundScope)
        backgroundScope.launch { store.buy("plus_yearly", "trial_7d") }
        runCurrent()
        store.answer(CheckoutChoice.BUY)
        runCurrent()
    }

    @Test
    fun `plus starts no ad SDK, loads and shows nothing and does not wait`() = runTest(main) {
        buyPlus()
        assertColdStartWithoutAds(MockBillingRepository(saved, clock, backgroundScope))
    }

    @Test
    fun `a store that never answers leaves the stored plus and does not hold the splash`() = runTest(main) {
        assertPlusOutlivesConnect { awaitCancellation() }
    }

    @Test
    fun `a store that fails to connect leaves the stored plus`() = runTest(main) {
        assertPlusOutlivesConnect { error("store is down") }
    }

    private suspend fun TestScope.assertPlusOutlivesConnect(failingConnect: suspend () -> Unit) {
        buyPlus()
        val store = MockBillingRepository(saved, clock, backgroundScope)
        var wasAsked = false
        val billing = object : BillingRepository by store {
            override suspend fun connect(products: List<ProductOffer>) {
                wasAsked = true
                failingConnect()
            }
        }

        assertColdStartWithoutAds(billing)

        assertEquals("the splash connects to the store", true, wasAsked)
        assertEquals(
            PlusStatus.Active("plus_yearly", LocalDate.of(2027, 1, 6), trialEndsOn = LocalDate.of(2027, 1, 13)),
            billing.plusStatus.first(),
        )
    }

    /** Ends 60 seconds after the start, long after the limit of connect. */
    private fun TestScope.assertColdStartWithoutAds(billing: BillingRepository) {
        val admob = FakeAdNetwork()
        val ads = AdManager(listOf(admob), saved, analytics, clock, backgroundScope, billing)
        val viewModel = SplashViewModel(
            noMonetization = null,
            isNewStart = true,
            onboarding = FakeOnboardingRepository(),
            config = ConfigRepository(
                remote = object : RemoteValues {
                    override suspend fun fetchAndActivate() = Unit
                    override suspend fun active() = emptyMap<String, String>()
                },
                dataStore = saved,
                isDebug = true,
            ),
            ads = ads,
            timeSource = testScheduler.timeSource,
            network = { true },
            billing = billing,
        )
        var isNextOpen = false
        backgroundScope.launch {
            viewModel.showAd(Robolectric.buildActivity(Activity::class.java).get())
            isNextOpen = true
        }
        runCurrent()
        assertEquals("the next screen opens at once", true, isNextOpen)
        viewModel.onLeft()
        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(false, viewModel.mayShowAd.value)
        assertEquals(emptyList<String>(), admob.calls)
        assertEquals(
            listOf(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, AdSkipReason.PLUS)),
            analytics.events.filterIsInstance<AnalyticsEvent.AdSkip>(),
        )
    }
}
