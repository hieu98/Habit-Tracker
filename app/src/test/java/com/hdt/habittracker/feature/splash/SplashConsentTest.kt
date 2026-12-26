package com.hdt.habittracker.feature.splash

import android.app.Activity
import android.app.Application
import com.hdt.habittracker.core.ads.AdConsent
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.AdNetwork
import com.hdt.habittracker.core.ads.AdSource
import com.hdt.habittracker.core.ads.ConsentForm
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.FakeConsentSdk
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.network.InternetGate
import com.hdt.habittracker.core.network.NetworkStatus
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.AdPlacement
import com.hdt.habittracker.domain.AdSkipReason
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeOnboardingRepository
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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

/** SPEC-MONETIZATION 1.2 and 1.3 on the splash. Time is virtual. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SplashConsentTest {

    private val main = StandardTestDispatcher()
    private val clock = FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York"))
    private val analytics = FakeAnalytics()
    private val saved = InMemoryPreferences()
    private val activity = Robolectric.buildActivity(Activity::class.java).get()
    private val admob = FakeAdNetwork()
    private val isOnline = MutableStateFlow(true)

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** The call of the screen of the last [start]. */
    private lateinit var splash: Job

    /** One start of the app. Returns how often the next screen has opened. */
    private fun TestScope.start(
        sdk: FakeConsentSdk = FakeConsentSdk(),
        ads: AdNetwork = admob,
        stored: InMemoryPreferences = saved,
        onViewModel: (SplashViewModel) -> Unit = {},
        screen: Activity = activity,
    ): () -> Int {
        var opened = 0
        val network = object : NetworkStatus {
            override fun isOnline() = isOnline.value
            override fun online() = isOnline
        }
        val config = ConfigRepository(
            remote = object : RemoteValues {
                override suspend fun fetchAndActivate() = Unit
                override suspend fun active() = mapOf("ad_splash" to """{"min_gap_ms": 0}""")
            },
            dataStore = stored,
            isDebug = true,
        )
        val viewModel = SplashViewModel(
            noMonetization = null,
            isNewStart = true,
            onboarding = FakeOnboardingRepository(),
            config = config,
            ads = AdManager(listOf(ads), stored, analytics, clock, backgroundScope),
            timeSource = testScheduler.timeSource,
            network = network,
            gate = InternetGate(network, config, billing = null, backgroundScope),
            consent = AdConsent(sdk, stored),
        )
        onViewModel(viewModel)
        splash = backgroundScope.launch {
            viewModel.showAd(screen)
            opened++
        }
        runCurrent()
        return { opened }
    }

    private val refused = listOf(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, AdSkipReason.CONSENT))

    @Test
    fun `an update that fails still shows the ad`() = runTest(main) {
        start(FakeConsentSdk(updates = { false }, isAllowed = false))

        assertEquals(1, admob.showCount)
    }

    @Test
    fun `an update that takes too long is given up after 2 seconds`() = runTest(main) {
        start(FakeConsentSdk(updates = { awaitCancellation() }, isAllowed = false))
        advanceTimeBy(1_999.milliseconds)
        assertEquals(emptyList<String>(), admob.calls)

        advanceTimeBy(2.milliseconds)
        assertEquals(1, admob.showCount)
    }

    @Test
    fun `without consent no SDK starts, and the reason is logged`() = runTest(main) {
        val opened = start(FakeConsentSdk(isAllowed = false))

        assertEquals(1, opened())
        assertEquals(emptyList<String>(), admob.calls)
        assertEquals(refused, analytics.events)
    }

    /** Section 1.2: no ads at all in this start, also not the ones of sections 3.7 to 3.9. */
    @Test
    fun `without consent no SDK starts later on a change of screen or a return`() = runTest(main) {
        // Nothing is loaded, as nothing was allowed to load.
        admob.isReady = false
        val stored = InMemoryPreferences()
        val manager = AdManager(listOf(admob), stored, analytics, clock, backgroundScope)
        val network = object : NetworkStatus {
            override fun isOnline() = true
            override fun online() = isOnline
        }
        val config = ConfigRepository(
            remote = object : RemoteValues {
                override suspend fun fetchAndActivate() = Unit
                override suspend fun active() = emptyMap<String, String>()
            },
            dataStore = stored,
            isDebug = true,
        )
        val viewModel = SplashViewModel(
            noMonetization = null,
            isNewStart = true,
            onboarding = FakeOnboardingRepository(),
            config = config,
            ads = manager,
            timeSource = testScheduler.timeSource,
            network = network,
            consent = AdConsent(FakeConsentSdk(isAllowed = false), stored),
        )
        backgroundScope.launch {
            viewModel.showAd(activity)
            viewModel.onLeft()
        }
        runCurrent()
        val resumed = MutableStateFlow(false)

        backgroundScope.launch { manager.showBetweenScreens(activity, resumed) { AppConfig() } }
        advanceTimeBy(60.seconds)
        manager.onBackground()
        backgroundScope.launch {
            manager.onForeground(activity, resumed, isInApp = true, isCovered = false) { AppConfig() }
        }
        advanceTimeBy(60.seconds)

        assertEquals(emptyList<String>(), admob.calls)
        val reasons = analytics.events.filterIsInstance<AnalyticsEvent.AdSkip>().map { it.reason }.toSet()
        assertEquals(setOf(AdSkipReason.CONSENT), reasons)
    }

    @Test
    fun `the form stops the clock, and the ad comes after it is closed`()= runTest(main) {
        val closed = CompletableDeferred<Unit>()
        val opened = start(FakeConsentSdk(form = ConsentForm { closed.await() }))

        advanceTimeBy(120.seconds)
        assertEquals(0, opened())
        assertEquals(emptyList<String>(), admob.calls)

        closed.complete(Unit)
        runCurrent()
        assertEquals(1, admob.showCount)
        assertEquals(1, opened())
    }

    @Test
    fun `a stored yes loads the ad without waiting for the update`() = runTest(main) {
        start()
        val second = FakeAdNetwork()

        start(FakeConsentSdk(updates = { awaitCancellation() }), second)

        assertEquals(1, second.showCount)
    }

    @Test
    fun `without a network nothing starts until it is back`() = runTest(main) {
        isOnline.value = false
        val opened = start()
        advanceTimeBy(120.seconds)
        assertEquals(0, opened())
        assertEquals(emptyList<String>(), admob.calls)

        isOnline.value = true
        runCurrent()

        assertEquals(1, admob.showCount)
        assertEquals(1, opened())
    }

    /** A load fails without a network, and works when it is asked again with one. */
    private inner class NeedsNetwork(private val fake: FakeAdNetwork) : AdNetwork by fake {
        fun loseLoads() {
            fake.isReady = false
            fake.hasFailed = true
        }

        private fun load() {
            if (isOnline.value) {
                fake.isReady = true
                fake.hasFailed = false
            } else {
                loseLoads()
            }
        }

        override suspend fun preload(ad: AdSource) {
            fake.preload(ad)
            if (!isOnline.value) loseLoads()
        }

        override fun retry(ad: AdSource) = load()
    }

    @Test
    fun `a network lost while the ad loads pauses the start and the ad still comes`() = runTest(main) {
        admob.isReady = false
        val ads = NeedsNetwork(admob)
        val opened = start(ads = ads)
        advanceTimeBy(1.seconds)
        isOnline.value = false
        // The load gives up only after the dialog is up.
        advanceTimeBy(5.seconds)
        ads.loseLoads()
        advanceTimeBy(120.seconds)
        assertEquals(0, opened())

        isOnline.value = true
        advanceTimeBy(5.seconds)

        assertEquals(1, admob.showCount)
        assertEquals(1, opened())
    }

    @Test
    fun `a form that loads late does not come over the ad or the next screen`() = runTest(main) {
        start()
        val second = FakeAdNetwork()
        var opened: () -> Int = { 0 }
        var isFormOverApp = false
        val sdk = FakeConsentSdk(
            form = ConsentForm { isFormOverApp = second.showCount > 0 || opened() > 0 },
            formLoad = { delay(3.seconds) },
        )

        opened = start(sdk, second)
        advanceTimeBy(10.seconds)

        assertEquals(1, second.showCount)
        assertEquals(false, isFormOverApp)
    }

    @Test
    fun `a form lost by turning the phone is shown again and its answer counts`() = runTest(main) {
        val first = Robolectric.buildActivity(Activity::class.java).setup()
        val second = Robolectric.buildActivity(Activity::class.java).setup().get()
        val gone = CompletableDeferred<Unit>()
        val answered = CompletableDeferred<Unit>()
        val formsOn = mutableListOf<Activity>()
        val sdk = FakeConsentSdk(isAllowed = false)
        // Like UmpConsentSdk: returns without an answer when the activity is destroyed.
        sdk.form = ConsentForm { screen ->
            formsOn += screen
            if (screen === second) {
                answered.await()
                sdk.isAllowed = true
            } else {
                gone.await()
            }
        }
        lateinit var viewModel: SplashViewModel
        start(sdk, screen = first.get(), onViewModel = { viewModel = it })

        // The old screen leaves, and its call with it.
        splash.cancel()
        first.destroy()
        gone.complete(Unit)
        runCurrent()
        var opened = 0
        backgroundScope.launch {
            viewModel.showAd(second)
            opened++
        }
        advanceTimeBy(120.seconds)
        assertEquals(listOf(first.get(), second), formsOn)
        assertEquals(0, opened)

        answered.complete(Unit)
        advanceTimeBy(1.seconds)

        assertEquals(1, admob.showCount)
        assertEquals(1, opened)
    }
}
