package com.hdt.habittracker.feature.splash

import android.app.Activity
import android.app.Application
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.hdt.habittracker.core.ads.AdConsent
import com.hdt.habittracker.core.ads.AdListener
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.AdNetwork
import com.hdt.habittracker.core.ads.AdSource
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.FakeConsentSdk
import com.hdt.habittracker.core.ads.FakeNativeContent
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.ads.NativeSlot
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.network.InternetGate
import com.hdt.habittracker.core.network.NetworkStatus
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeOnboardingRepository
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SPEC-MONETIZATION 3.11: consent, leaving the splash and a second start in the same process. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SplashNativeLifecycleTest {

    private val main = StandardTestDispatcher()

    private val fake = FakeAdNetwork(hasSplashNative = true)

    /** Preload ids that start with one of these have no ad yet. */
    private val notReady = mutableSetOf<String>()

    /** Preload ids that start with one of these fail to load. */
    private val broken = mutableSetOf<String>()

    private val splashNatives = mutableListOf<FakeNativeContent>()

    private val network = object : AdNetwork by fake {
        private fun AdSource.isIn(prefixes: Set<String>) = prefixes.any { preloadId.startsWith(it) }

        override suspend fun isReady(ad: AdSource) =
            !ad.isIn(notReady) && !ad.isIn(broken) && fake.isReady(ad)

        override fun hasFailed(ad: AdSource) = ad.isIn(broken) || fake.hasFailed(ad)

        override suspend fun takeNative(ad: AdSource, listener: AdListener) = FakeNativeContent()
            .also { if (ad.preloadId.startsWith("native_splash")) splashNatives += it }
    }

    private val saved = InMemoryPreferences()
    private var fetchMillis = 0L

    private val config = ConfigRepository(
        remote = object : RemoteValues {
            override suspend fun fetchAndActivate() = delay(fetchMillis)
            override suspend fun active() = emptyMap<String, String>()
        },
        dataStore = saved,
        isDebug = true,
    )

    private val activity by lazy { Robolectric.buildActivity(Activity::class.java).get() }

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.adManager() = AdManager(
        listOf(network),
        saved,
        FakeAnalytics(),
        FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York")),
        backgroundScope,
    )

    private fun TestScope.viewModel(
        ads: AdManager,
        status: NetworkStatus = NetworkStatus { true },
        gate: InternetGate? = null,
        consent: AdConsent? = null,
        onboarding: FakeOnboardingRepository = FakeOnboardingRepository(),
    ) = SplashViewModel(
        noMonetization = null,
        isNewStart = true,
        onboarding = onboarding,
        config = config,
        ads = ads,
        timeSource = testScheduler.timeSource,
        network = status,
        gate = gate,
        consent = consent,
    )

    /** The last start allowed ads, the answer of this one is no and comes after 500 ms. */
    private suspend fun refusedConsent(): AdConsent {
        saved.edit { it[booleanPreferencesKey("can_request_ads")] = true }
        val sdk = FakeConsentSdk(updates = { delay(500.milliseconds); true }, isAllowed = false)
        return AdConsent(sdk, saved)
    }

    @Test
    fun `refused consent before the new config leaves the splash without a native ad`() = runTest(main) {
        notReady += "splash"
        fetchMillis = 2_000
        val viewModel = viewModel(adManager(), consent = refusedConsent())
        backgroundScope.launch { viewModel.showAd(activity) }

        advanceTimeBy(1.seconds)
        assertEquals("after the answer", NativeSlot.Hidden, viewModel.nativeAd.value)

        advanceTimeBy(2.seconds)
        assertEquals("after the new config", NativeSlot.Hidden, viewModel.nativeAd.value)
    }

    @Test
    fun `refused consent takes the native ad away also after a start without a network`() = runTest(main) {
        notReady += "splash"
        val isOnline = MutableStateFlow(false)
        val status = object : NetworkStatus {
            override fun isOnline() = isOnline.value
            override fun online() = isOnline
        }
        val gate = InternetGate(status, config, billing = null, backgroundScope)
        val viewModel = viewModel(adManager(), status, gate, refusedConsent())
        backgroundScope.launch { viewModel.showAd(activity) }
        advanceTimeBy(5.seconds)

        isOnline.value = true
        advanceTimeBy(5.seconds)

        assertEquals(NativeSlot.Hidden, viewModel.nativeAd.value)
    }

    @Test
    fun `an onboarding native ad that failed is loaded again in the next start`() = runTest(main) {
        // No interstitial, so that no start counts against the gap of the next one.
        broken += "splash"
        broken += "native_onboarding"
        val ads = adManager()
        val onboarding = FakeOnboardingRepository(done = false)
        suspend fun TestScope.start() {
            val viewModel = viewModel(ads, onboarding = onboarding)
            backgroundScope.launch { viewModel.isOnboardingDone.collect {} }
            backgroundScope.launch {
                viewModel.showAd(activity)
                viewModel.onLeft()
            }
            advanceTimeBy(40.seconds)
        }
        start()
        assertEquals(NativeSlot.Hidden, ads.nativeAd.value)

        broken -= "native_onboarding"
        start()

        assertTrue("was ${ads.nativeAd.value}", ads.nativeAd.value is NativeSlot.Ready)
    }

    @Test
    fun `the native ad of a splash that was closed is destroyed by the next start`() = runTest(main) {
        notReady += "splash"
        val ads = adManager()
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { viewModel(ads) } }
        val first = ViewModelProvider(store, factory)[SplashViewModel::class.java]
        backgroundScope.launch { first.showAd(activity) }
        advanceTimeBy(1.seconds)
        val shown = splashNatives.single()

        // The user leaves the app on the splash, and opens it again.
        store.clear()
        runCurrent()
        val second = viewModel(ads)
        backgroundScope.launch { second.showAd(activity) }
        advanceTimeBy(1.seconds)

        assertTrue(shown.isDestroyed)
    }
}
