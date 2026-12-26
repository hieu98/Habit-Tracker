package com.hdt.habittracker.feature.splash

import android.app.Activity
import android.app.Application
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.AdNetwork
import com.hdt.habittracker.core.ads.AdResult
import com.hdt.habittracker.core.ads.AdSource
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.InMemoryPreferences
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
import com.hdt.habittracker.domain.FakeOnboardingRepository
import java.time.Instant
import java.time.ZoneId
import java.util.Currency
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SPEC-MONETIZATION 3.4 and 3.5, without the screen: time is virtual. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppOpenAdTest {

    private val main = StandardTestDispatcher()
    private val clock = FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York"))
    private val analytics = FakeAnalytics()

    /** Stays between two starts of the app, like the file on a phone. */
    private val saved = InMemoryPreferences()
    private val activity = Robolectric.buildActivity(Activity::class.java).get()

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** One interstitial for each of the [networks], in this order. */
    private fun slot(
        vararg networks: String = arrayOf("admob", "pangle"),
        fields: String = "\"enable\": true",
        timeoutMs: Int = 12_000,
    ): Map<String, String> {
        fun list(type: String) = networks.joinToString {
            """{"network": "$it", "type": "$type", "ad_unit": "$it-$type", "timeout_ms": $timeoutMs}"""
        }
        return mapOf(
            "ad_splash" to """{$fields, "list_ads": [${list("inter")}]}""",
            "ad_reward_freeze" to """{"list_ads": [${list("rewarded")}]}""",
        )
    }

    private fun totalTimeout(ms: Int) = AppConfig().run { copy(adSplash = adSplash.copy(totalTimeoutMs = ms)) }

    /** The splash of one start of the app. [nextScreenCount] is how often the next screen opened. */
    private inner class Start(
        scope: TestScope,
        vararg networks: FakeAdNetwork,
        config: Map<String, String> = slot(),
        fetchTime: Duration = Duration.ZERO,
        isNewStart: Boolean = true,
    ) {
        var nextScreenCount = 0
        val viewModel = SplashViewModel(
            noMonetization = null,
            isNewStart = isNewStart,
            onboarding = FakeOnboardingRepository(),
            config = ConfigRepository(
                remote = object : RemoteValues {
                    override suspend fun fetchAndActivate() = delay(fetchTime)
                    override suspend fun active() = config
                },
                dataStore = saved,
                isDebug = true,
            ),
            ads = AdManager(networks.toList(), saved, analytics, clock, scope.backgroundScope),
            timeSource = scope.testScheduler.timeSource,
            network = { true },
        )

        init {
            scope.backgroundScope.launch {
                viewModel.showAd(activity)
                nextScreenCount++
            }
            scope.runCurrent()
        }
    }

    private fun skips() = analytics.events.filterIsInstance<AnalyticsEvent.AdSkip>()

    private fun skipped(reason: AdSkipReason) = listOf(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, reason))

    @Test
    fun `the next screen opens as soon as the ad is on the screen, and not again after the close`() = runTest(main) {
        val admob = FakeAdNetwork()
        val start = Start(this, admob)
        assertEquals(listOf("initialize", "preload", "show"), admob.calls)
        assertEquals("the ad is on the screen", 1, start.nextScreenCount)

        start.viewModel.onResumedChange(false)
        advanceTimeBy(60.seconds)
        admob.finish()
        runCurrent()

        assertEquals(1, start.nextScreenCount)
        assertEquals(emptyList<Any>(), skips())
    }

    @Test
    fun `an error after the ad was on the screen opens nothing again`() = runTest(main) {
        val admob = FakeAdNetwork()
        val pangle = FakeAdNetwork(AdNetworkId.PANGLE)
        val start = Start(this, admob, pangle)
        assertEquals("the ad is on the screen", 1, start.nextScreenCount)

        admob.finish(AdResult.Failed("broken"))
        advanceTimeBy(60.seconds)

        assertEquals(1, start.nextScreenCount)
        assertEquals(0, pangle.showCount)
        assertEquals(emptyList<Any>(), skips())
    }

    @Test
    fun `an ad that the SDK only reports when it closes opens the next screen then`() = runTest(main) {
        val admob = FakeAdNetwork(reportsShown = false)
        val start = Start(this, admob)
        start.viewModel.onResumedChange(false)
        advanceTimeBy(60.seconds)
        assertEquals(0, start.nextScreenCount)

        admob.finish()
        runCurrent()

        assertEquals(1, start.nextScreenCount)
        assertEquals(emptyList<Any>(), skips())
    }

    @Test
    fun `callbacks that come twice change nothing`() = runTest(main) {
        val admob = FakeAdNetwork()
        val start = Start(this, admob)
        admob.listener.onShown()

        admob.finish()
        admob.finish()
        runCurrent()
        admob.finish(AdResult.Failed("late"))
        advanceTimeBy(60.seconds)

        assertEquals(1, start.nextScreenCount)
        assertEquals(1, admob.showCount)
        assertEquals(1, analytics.events.size)
    }

    @Test
    fun `an error while showing opens the next screen once`() = runTest(main) {
        val admob = FakeAdNetwork(reportsShown = false)
        val start = Start(this, admob)

        admob.finish(AdResult.Failed("broken"))
        advanceTimeBy(60.seconds)

        assertEquals(1, start.nextScreenCount)
        assertEquals(1, admob.showCount)
        assertEquals(skipped(AdSkipReason.ERROR), analytics.events)
    }

    @Test
    fun `no ad in time opens the next screen at total_timeout_ms, fetch included`() = runTest(main) {
        val admob = FakeAdNetwork(isReady = false)
        val config = slot(fields = "\"total_timeout_ms\": 5000")
        val start = Start(this, admob, config = config, fetchTime = 10.seconds)

        advanceTimeBy(4_999.milliseconds)
        assertEquals(0, start.nextScreenCount)
        advanceTimeBy(2.milliseconds)
        assertEquals(1, start.nextScreenCount)

        admob.isReady = true
        advanceTimeBy(60.seconds)
        assertEquals(1, start.nextScreenCount)
        assertEquals(0, admob.showCount)
        assertEquals(skipped(AdSkipReason.TIMEOUT), analytics.events)
    }

    @Test
    fun `an ad that gets ready in the background is not shown after the return`() = runTest(main) {
        val admob = FakeAdNetwork(isReady = false)
        val start = Start(this, admob)
        start.viewModel.onResumedChange(false)
        admob.isReady = true
        advanceTimeBy(1.seconds)
        start.viewModel.onResumedChange(true)
        advanceTimeBy(60.seconds)

        assertEquals(1, start.nextScreenCount)
        assertEquals(0, admob.showCount)
        assertEquals(skipped(AdSkipReason.BACKGROUND), analytics.events)
    }

    @Test
    fun `an SDK that reports nothing does not keep the user on the splash`() = runTest(main) {
        val admob = FakeAdNetwork(reportsShown = false)
        val start = Start(this, admob)
        start.viewModel.onResumedChange(false)
        advanceTimeBy(60.seconds)
        assertEquals(0, start.nextScreenCount)

        start.viewModel.onResumedChange(true)
        advanceTimeBy(4.seconds)
        assertEquals(1, start.nextScreenCount)

        admob.finish()
        advanceTimeBy(60.seconds)
        assertEquals(1, start.nextScreenCount)
    }

    @Test
    fun `ads_enabled off starts no SDK`() = runTest(main) {
        val admob = FakeAdNetwork()
        val start = Start(this, admob, config = mapOf("ads_enabled" to "false"))

        assertEquals(1, start.nextScreenCount)
        assertEquals(emptyList<String>(), admob.calls)
        assertEquals(skipped(AdSkipReason.DISABLED), analytics.events)
    }

    @Test
    fun `ad_splash off shows nothing`() = runTest(main) {
        val admob = FakeAdNetwork()
        Start(this, admob, config = slot(fields = "\"enable\": false"))

        assertEquals(0, admob.showCount)
        assertEquals(skipped(AdSkipReason.DISABLED), analytics.events)
    }

    @Test
    fun `a network that is not in the list is not started`() = runTest(main) {
        val admob = FakeAdNetwork()
        val pangle = FakeAdNetwork(AdNetworkId.PANGLE)
        // The native ad of the splash is always of AdMob.
        Start(this, admob, pangle, config = slot("pangle") + ("ad_native_splash" to """{"enable": false}"""))

        assertEquals(emptyList<String>(), admob.calls)
        assertEquals(1, pangle.showCount)
    }

    @Test
    fun `the first ad comes at the start number of the config`() = runTest(main) {
        val config = slot(fields = "\"from_session\": 3")
        val shown = List(3) { FakeAdNetwork().also { Start(this, it, config = config) }.showCount }

        assertEquals(listOf(0, 0, 1), shown)
        assertEquals(skipped(AdSkipReason.CAP) + skipped(AdSkipReason.CAP), skips())
    }

    @Test
    fun `two ads are at least min_gap_ms apart`() = runTest(main) {
        fun showCount(): Int = FakeAdNetwork().also { Start(this, it) }.showCount
        assertEquals(1, showCount())

        clock.now = clock.now.plusSeconds(29)
        assertEquals(0, showCount())
        assertEquals(skipped(AdSkipReason.CAP), skips())

        clock.now = clock.now.plusSeconds(1)
        assertEquals(1, showCount())
    }

    @Test
    fun `an activity that Android brings back shows no ad`() = runTest(main) {
        val admob = FakeAdNetwork()
        val start = Start(this, admob, isNewStart = false)

        assertEquals(1, start.nextScreenCount)
        assertEquals(emptyList<String>(), admob.calls)
        assertEquals(emptyList<Any>(), analytics.events)
    }

    @Test
    fun `the first network has priority until the time is over`() = runTest(main) {
        val admob = FakeAdNetwork(isReady = false)
        val pangle = FakeAdNetwork(AdNetworkId.PANGLE)
        Start(this, admob, pangle, config = slot(timeoutMs = 8_000))

        advanceTimeBy(7.seconds)
        assertEquals(0, pangle.showCount)
        advanceTimeBy(2.seconds)
        assertEquals(1, pangle.showCount)
    }

    @Test
    fun `the second network does not wait for one that failed to load`() = runTest(main) {
        val admob = FakeAdNetwork(isReady = false, hasFailed = true)
        val pangle = FakeAdNetwork(AdNetworkId.PANGLE)
        Start(this, admob, pangle)

        assertEquals(0, currentTime)
        assertEquals(1, pangle.showCount)
    }

    @Test
    fun `an ad that can not be shown is replaced by the next network, once`() = runTest(main) {
        val admob = FakeAdNetwork(reportsShown = false)
        val pangle = FakeAdNetwork(AdNetworkId.PANGLE, reportsShown = false)
        val start = Start(this, admob, pangle)

        admob.finish(AdResult.Failed("broken"))
        runCurrent()
        assertEquals(1, pangle.showCount)
        pangle.finish(AdResult.Failed("broken"))
        advanceTimeBy(60.seconds)

        assertEquals(1, start.nextScreenCount)
        assertEquals(1, admob.showCount)
        assertEquals(1, pangle.showCount)
        assertEquals(skipped(AdSkipReason.ERROR), analytics.events)
    }

    @Test
    fun `ad_show and ad_revenue have all parameters`() = runTest(main) {
        val admob = FakeAdNetwork(isReady = false)
        Start(this, admob)
        advanceTimeBy(1_950.milliseconds)
        admob.isReady = true
        advanceTimeBy(100.milliseconds)
        admob.listener.onRevenue(0.0125, Currency.getInstance("USD"))

        assertEquals(
            listOf(
                AnalyticsEvent.AdShow(
                    AdPlacement.APP_OPEN,
                    AdFormat.INTERSTITIAL,
                    AdNetworkId.ADMOB,
                    waitMs = 2_000,
                ),
                AnalyticsEvent.AdRevenue(
                    AdPlacement.APP_OPEN,
                    AdNetworkId.ADMOB,
                    0.0125,
                    Currency.getInstance("USD"),
                ),
            ),
            analytics.events,
        )
    }

    @Test
    fun `an SDK that throws while starting does not stop the app`() = runTest(main) {
        val fake = FakeAdNetwork(isReady = false)
        val broken = object : AdNetwork by fake {
            override suspend fun initialize() = error("no SDK on this device")
        }
        // Like the scope of the app. The one of the test would report the error itself.
        val scope = CoroutineScope(SupervisorJob() + main)
        val ads = AdManager(listOf(broken), saved, analytics, clock, scope)

        val isReady = ads.prepareAppOpen(AppConfig(), testScheduler.timeSource.markNow())

        assertTrue(!isReady)
        assertEquals("nothing to wait for", 0, currentTime)
        assertEquals(skipped(AdSkipReason.ERROR), analytics.events)
    }

    /** Like GMA Next-Gen: asking for an ad before the SDK has started throws. */
    private class SlowStartNetwork(
        private val startTime: Duration,
        fake: FakeAdNetwork = FakeAdNetwork(),
    ) : AdNetwork by fake {
        private var isStarted = false

        override suspend fun initialize() {
            delay(startTime)
            isStarted = true
        }

        override suspend fun isReady(ad: AdSource): Boolean {
            check(isStarted) { "MobileAds.initialize must be called before using the Google Mobile Ads SDK." }
            return true
        }
    }

    @Test
    fun `an SDK that has not started at total_timeout_ms counts as no ad in time`() = runTest(main) {
        val ads = AdManager(listOf(SlowStartNetwork(60.seconds)), saved, analytics, clock, backgroundScope)

        val isReady = ads.prepareAppOpen(totalTimeout(5_000), testScheduler.timeSource.markNow())

        assertTrue(!isReady)
        assertEquals(5_000, currentTime)
        assertEquals(skipped(AdSkipReason.TIMEOUT), analytics.events)
    }

    @Test
    fun `the splash waits for an SDK that starts late and then has an ad`() = runTest(main) {
        val ads = AdManager(listOf(SlowStartNetwork(2.seconds)), saved, analytics, clock, backgroundScope)

        val isReady = ads.prepareAppOpen(totalTimeout(5_000), testScheduler.timeSource.markNow())

        assertTrue(isReady)
        assertEquals(emptyList<Any>(), analytics.events)
    }
}
