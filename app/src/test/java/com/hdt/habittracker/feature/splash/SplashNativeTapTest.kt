package com.hdt.habittracker.feature.splash

import android.app.Activity
import android.app.Application
import com.hdt.habittracker.core.ads.AdListener
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.AdNetwork
import com.hdt.habittracker.core.ads.AdSource
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.FakeNativeContent
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeOnboardingRepository
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** SPEC-MONETIZATION 3.11: the user leaves through the native ad of the splash. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SplashNativeTapTest {

    private val main = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a tap on the native ad and back shows no interstitial and opens the next screen`() = runTest(main) {
        val fake = FakeAdNetwork(hasSplashNative = true)
        var listener: AdListener? = null
        val network = object : AdNetwork by fake {
            override suspend fun takeNative(ad: AdSource, listener_: AdListener) =
                FakeNativeContent().also { listener = listener_ }
        }
        val saved = InMemoryPreferences()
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
            ads = AdManager(
                listOf(network),
                saved,
                FakeAnalytics(),
                FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York")),
                backgroundScope,
            ),
            timeSource = testScheduler.timeSource,
            network = { true },
        )
        var opened = 0
        backgroundScope.launch {
            viewModel.showAd(Robolectric.buildActivity(Activity::class.java).get())
            opened++
        }
        runCurrent()

        checkNotNull(listener).onClicked()
        viewModel.onResumedChange(false)
        advanceTimeBy(5.seconds)
        viewModel.onResumedChange(true)
        advanceTimeBy(5.seconds)

        assertEquals(0, fake.showCount)
        assertEquals(1, opened)
    }
}
