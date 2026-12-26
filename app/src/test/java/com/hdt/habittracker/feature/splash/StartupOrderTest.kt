package com.hdt.habittracker.feature.splash

import android.app.Activity
import android.app.Application
import com.hdt.habittracker.core.ads.AdConsent
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.AdNetwork
import com.hdt.habittracker.core.ads.AdSource
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.FakeConsentSdk
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.data.MockBillingRepository
import com.hdt.habittracker.domain.AdPlacement
import com.hdt.habittracker.domain.AdSkipReason
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.PlusStatus
import com.hdt.habittracker.domain.ProductOffer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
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

/** SPEC-MONETIZATION 1.1: what the steps of a start wait for. Time is virtual. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StartupOrderTest {

    private val main = StandardTestDispatcher()
    private val clock = FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York"))
    private val analytics = FakeAnalytics()
    private val saved = InMemoryPreferences()
    private val plus = MutableStateFlow<PlusStatus>(PlusStatus.Free)
    private val active = PlusStatus.Active("plus_yearly", LocalDate.EPOCH, null)
    private lateinit var manager: AdManager

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun allowAdsInLastStart() {
        AdConsent(FakeConsentSdk(), saved)
            .gather(MutableStateFlow(Robolectric.buildActivity(Activity::class.java).get()), { true }, {})
    }

    /** Returns whether the next screen is open. */
    private fun TestScope.start(
        ads: AdNetwork,
        sdk: FakeConsentSdk = FakeConsentSdk(),
        fetch: suspend () -> Unit = {},
        connect: suspend () -> Unit = {},
        totalMs: Int = 30_000,
    ): () -> Boolean {
        val billing = object : BillingRepository by MockBillingRepository(saved, clock, backgroundScope) {
            override val plusStatus = plus
            override suspend fun connect(products: List<ProductOffer>) = connect()
        }
        manager = AdManager(listOf(ads), saved, analytics, clock, backgroundScope, billing)
        val viewModel = SplashViewModel(
            noMonetization = null,
            isNewStart = true,
            onboarding = FakeOnboardingRepository(),
            config = ConfigRepository(
                remote = object : RemoteValues {
                    override suspend fun fetchAndActivate() = fetch()
                    override suspend fun active() =
                        mapOf("ad_splash" to """{"min_gap_ms": 0, "total_timeout_ms": $totalMs}""")
                },
                dataStore = saved,
                isDebug = true,
            ),
            ads = manager,
            timeSource = testScheduler.timeSource,
            network = { true },
            billing = billing,
            consent = AdConsent(sdk, saved),
        )
        var isOpen = false
        backgroundScope.launch {
            viewModel.showAd(Robolectric.buildActivity(Activity::class.java).get())
            isOpen = true
        }
        runCurrent()
        return { isOpen }
    }

    private fun skips() = analytics.events.filterIsInstance<AnalyticsEvent.AdSkip>()

    private fun skipped(reason: AdSkipReason) = listOf(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, reason))

    @Test
    fun `with a stored yes the ad loads as soon as the SDK is ready, before every other answer`() = runTest(main) {
        allowAdsInLastStart()
        val sdkStart = CompletableDeferred<Unit>()
        val fake = FakeAdNetwork(isReady = false)
        val ads = object : AdNetwork by fake {
            override suspend fun initialize() = sdkStart.await()
        }
        start(
            ads,
            FakeConsentSdk(updates = { awaitCancellation() }),
            fetch = { awaitCancellation() },
            connect = { awaitCancellation() },
        )
        assertEquals(emptyList<AdSource>(), fake.preloaded)

        sdkStart.complete(Unit)
        runCurrent()

        assertEquals(1, fake.preloaded.size)
    }

    @Test
    fun `the first ad does not wait for the store`() = runTest(main) {
        val ads = FakeAdNetwork()

        start(ads, connect = { awaitCancellation() })

        assertEquals(1, ads.showCount)
    }

    @Test
    fun `consent refused while the ad loads drops the ad and opens the app`() = runTest(main) {
        allowAdsInLastStart()
        val ads = FakeAdNetwork(isReady = false)
        val isOpen = start(ads, FakeConsentSdk(updates = { delay(1.seconds); true }, isAllowed = false))
        assertEquals(1, ads.preloaded.size)

        advanceTimeBy(1_200.milliseconds)
        assertEquals(true, isOpen())
        assertEquals(ads.preloaded, ads.dropped)

        ads.isReady = true
        advanceTimeBy(60.seconds)
        assertEquals(1, ads.preloaded.size)
        assertEquals(0, ads.showCount)
        assertEquals(skipped(AdSkipReason.CONSENT), skips())
    }

    @Test
    fun `plus that the store reports while the ad loads drops the ad and opens the app`() = runTest(main) {
        allowAdsInLastStart()
        val ads = FakeAdNetwork(isReady = false)
        // After the new config is here.
        val isOpen = start(ads, connect = { delay(2_500.milliseconds); plus.value = active })
        assertEquals(1, ads.preloaded.size)

        advanceTimeBy(2_700.milliseconds)
        assertEquals(true, isOpen())
        assertEquals(ads.preloaded, ads.dropped)

        ads.isReady = true
        advanceTimeBy(60.seconds)
        assertEquals(1, ads.preloaded.size)
        assertEquals(0, ads.showCount)
        assertEquals(skipped(AdSkipReason.PLUS), skips())
    }

    @Test
    fun `plus that comes while the SDK starts loads nothing`() = runTest(main) {
        allowAdsInLastStart()
        val sdkStart = CompletableDeferred<Unit>()
        val fake = FakeAdNetwork()
        val ads = object : AdNetwork by fake {
            override suspend fun initialize() = sdkStart.await()
        }
        val isOpen = start(ads)

        plus.value = active
        sdkStart.complete(Unit)
        advanceTimeBy(1.seconds)

        assertEquals(true, isOpen())
        assertEquals(emptyList<AdSource>(), fake.preloaded)
        assertEquals(0, fake.showCount)
    }

    private fun assertOpensInTime(
        ads: AdNetwork = FakeAdNetwork(isReady = false),
        sdk: FakeConsentSdk = FakeConsentSdk(),
        fetch: suspend () -> Unit = {},
        connect: suspend () -> Unit = {},
    ) = runTest(main) {
        val isOpen = start(ads, sdk, fetch, connect, totalMs = 3_000)
        advanceTimeBy(3_001.milliseconds)
        assertEquals(true, isOpen())
    }

    @Test
    fun `a consent update that hangs does not hold the splash`() =
        assertOpensInTime(sdk = FakeConsentSdk(updates = { awaitCancellation() }))

    @Test
    fun `a consent update that throws does not hold the splash`() =
        assertOpensInTime(sdk = FakeConsentSdk(updates = { error("no UMP") }))

    @Test
    fun `a consent form that hangs while it loads does not hold the splash`() = assertOpensInTime(
        sdk = FakeConsentSdk(
            updates = { delay(1_900.milliseconds); true },
            form = { },
            formLoad = { awaitCancellation() },
        ),
    )

    @Test
    fun `a fetch that hangs does not hold the splash`() = assertOpensInTime(fetch = { awaitCancellation() })

    @Test
    fun `a store that hangs does not hold the splash`() = assertOpensInTime(connect = { awaitCancellation() })

    @Test
    fun `a store that throws does not hold the splash`() = assertOpensInTime(connect = { error("no store") })

    @Test
    fun `an SDK that hangs does not hold the splash`() = assertOpensInTime(
        ads = object : AdNetwork by FakeAdNetwork(isReady = false) {
            override suspend fun initialize() = awaitCancellation()
        },
    )

    @Test
    fun `an SDK that throws does not hold the splash`() = assertOpensInTime(
        ads = object : AdNetwork by FakeAdNetwork(isReady = false) {
            override suspend fun initialize() = error("no SDK")
        },
    )

    @Test
    fun `a load that hangs does not hold the splash`() = assertOpensInTime(
        ads = object : AdNetwork by FakeAdNetwork(isReady = false) {
            override suspend fun preload(ad: AdSource) = awaitCancellation()
        },
    )
}
