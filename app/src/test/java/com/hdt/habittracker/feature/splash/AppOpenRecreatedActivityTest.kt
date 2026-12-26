package com.hdt.habittracker.feature.splash

import android.app.Application
import android.os.Bundle
import android.os.Looper
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.startup.InitializationProvider
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.ConsentSdk
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.FakeConsentSdk
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.network.NetworkStatus
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.SettingsRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** SPEC-MONETIZATION 3.8: the app open ad on a return to Home, also when the activity is new. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppOpenRecreatedActivityTest {

    private val admob = FakeAdNetwork()
    private val clock = FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York"))

    private val koin = object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            // Robolectric does not start it, and without it the app never hears of the background.
            Robolectric.setupContentProvider(
                InitializationProvider::class.java,
                "${app.packageName}.androidx-startup",
            )
            startKoin {
                androidContext(app)
                val fakes = module {
                    single<Clock> { clock }
                    single<HabitRepository> { FakeHabitRepository() }
                    single<CheckInRepository> { FakeCheckInRepository(clock) }
                    single<HomeNoticeRepository> { FakeHomeNoticeRepository() }
                    single<SettingsRepository> { FakeSettingsRepository() }
                    single<OnboardingRepository> { FakeOnboardingRepository() }
                    single<Analytics> { FakeAnalytics() }
                    single<DataStore<Preferences>> { InMemoryPreferences() }
                    single<RemoteValues> {
                        object : RemoteValues {
                            override suspend fun fetchAndActivate() = Unit
                            override suspend fun active() = emptyMap<String, String>()
                        }
                    }
                    single<NetworkStatus> { NetworkStatus { true } }
                    single<ConsentSdk> { FakeConsentSdk() }
                    single {
                        AdManager(listOf(admob), get(), get(), get(), CoroutineScope(Dispatchers.Unconfined))
                    }
                }
                modules(appModule, fakes)
            }
        }

        override fun after() = stopKoin()
    }

    private val compose = createEmptyComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(koin).around(compose)

    private fun appOpenCount() = admob.shown.count { it.format == AdFormat.APP_OPEN }

    /** A start of the app up to Home, with the splash ad closed and long ago. */
    private fun openHome(): ActivityController<MainActivity> {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        compose.waitForIdle()
        if (admob.showCount > 0) controller.get().runOnUiThread { admob.finish() }
        compose.waitForIdle()
        clock.now = clock.now.plusSeconds(3_600)
        assertEquals(0, appOpenCount())
        return controller
    }

    /** ProcessLifecycleOwner reports the background a bit after the activity has stopped. */
    private fun waitForBackground() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))

    /**
     * The control for the test below: the same return without a new activity.
     *
     * It has its own SDK, so its own sandbox. AppInitializer is static: in a shared sandbox the second
     * test would keep ProcessLifecycleOwner on the application of the first.
     */
    @Test
    @Config(sdk = [36])
    fun `a return to Home shows the app open ad`() {
        val controller = openHome()

        controller.pause().stop()
        waitForBackground()
        controller.restart().resume()
        compose.waitForIdle()

        assertEquals(1, appOpenCount())
        controller.pause().stop().destroy()
        waitForBackground()
    }

    @Test
    fun `a return shows the app open ad when the activity was destroyed in the background`() {
        val first = openHome()

        val state = Bundle()
        first.pause().stop().saveInstanceState(state)
        waitForBackground()
        first.destroy()
        // The order of the system: the start comes before the first frame of the new activity.
        val second = Robolectric.buildActivity(MainActivity::class.java)
            .create(state)
            .start()
            .restoreInstanceState(state)
            .postCreate(state)
            .resume()
            .visible()
        compose.waitForIdle()

        assertEquals(1, appOpenCount())
        second.pause().stop().destroy()
        waitForBackground()
    }
}
