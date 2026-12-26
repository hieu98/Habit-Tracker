package com.hdt.habittracker.feature.splash

import android.app.Activity
import android.app.Application
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.network.InternetGate
import com.hdt.habittracker.core.network.NetworkStatus
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeOnboardingRepository
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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

/** SPEC-MONETIZATION 1.3: the network goes away while the splash loads. Time is virtual. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SplashNetworkLossTest {

    private val main = StandardTestDispatcher()
    private val isOnline = MutableStateFlow(true)
    private val network = object : NetworkStatus {
        override fun isOnline() = isOnline.value
        override fun online() = isOnline
    }
    private var fetchCount = 0
    private val remote = object : RemoteValues {
        override suspend fun fetchAndActivate() {
            fetchCount++
        }

        override suspend fun active() = emptyMap<String, String>()
    }
    private val config = ConfigRepository(remote, InMemoryPreferences(), isDebug = true)

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the config is fetched again when the network is back, also after turning the phone`() = runTest(main) {
        val admob = FakeAdNetwork(isReady = false)
        val analytics = FakeAnalytics()
        val clock = FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York"))
        val viewModel = SplashViewModel(
            noMonetization = null,
            isNewStart = true,
            onboarding = FakeOnboardingRepository(),
            config = config,
            ads = AdManager(listOf(admob), InMemoryPreferences(), analytics, clock, backgroundScope),
            timeSource = testScheduler.timeSource,
            network = network,
            gate = InternetGate(network, config, billing = null, backgroundScope),
        )
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        val first = backgroundScope.launch { viewModel.showAd(activity) }
        advanceTimeBy(1.seconds)
        assertEquals(1, fetchCount)

        isOnline.value = false
        // Longer than the 30 seconds that the splash waits at most.
        advanceTimeBy(60.seconds)
        first.cancel()
        backgroundScope.launch { viewModel.showAd(activity) }
        advanceTimeBy(60.seconds)
        assertEquals(1, fetchCount)

        isOnline.value = true
        advanceTimeBy(1.seconds)
        assertEquals(2, fetchCount)

        admob.isReady = true
        advanceTimeBy(1.seconds)
        assertEquals(1, admob.showCount)
        assertEquals("one ad_show and no ad_skip", 1, analytics.events.size)
    }

    @Test
    fun `no_monetization opens the app also after a start with ads in the same process`() = runTest(main) {
        val gate = InternetGate(network, config, billing = null, backgroundScope)
        gate.start(noMonetization = null)
        runCurrent()
        config.load(noMonetization = null)
        isOnline.value = false
        advanceTimeBy(3.seconds)
        assertEquals(true, gate.isBlocked.value)

        gate.start(noMonetization = true)
        runCurrent()

        assertEquals(false, gate.isBlocked.value)
    }
}
