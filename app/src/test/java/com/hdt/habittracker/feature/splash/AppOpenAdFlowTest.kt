package com.hdt.habittracker.feature.splash

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.network.NetworkStatus
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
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
import com.hdt.habittracker.domain.ScreenName
import com.hdt.habittracker.domain.SettingsRepository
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val TAGLINE = "Miss a day. Keep your streak."
private const val HOME = "Add your first habit"

/** The ad between the splash and Home, with the real activity. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppOpenAdFlowTest {

    private val admob = FakeAdNetwork()
    private val analytics = FakeAnalytics()

    private val koin = object : ExternalResource() {
        override fun before() {
            startKoin {
                androidContext(RuntimeEnvironment.getApplication())
                val fakes = module {
                    single<HabitRepository> { FakeHabitRepository() }
                    single<CheckInRepository> { FakeCheckInRepository(get()) }
                    single<HomeNoticeRepository> { FakeHomeNoticeRepository() }
                    single<SettingsRepository> { FakeSettingsRepository() }
                    single<OnboardingRepository> { FakeOnboardingRepository() }
                    single<Analytics> { analytics }
                    single<DataStore<Preferences>> { InMemoryPreferences() }
                    single<RemoteValues> {
                        object : RemoteValues {
                            override suspend fun fetchAndActivate() = Unit
                            // No gap, so that only the rule for a new start can stop a second ad.
                            override suspend fun active() = mapOf("ad_splash" to """{"min_gap_ms": 0}""")
                        }
                    }
                    single<NetworkStatus> { NetworkStatus { true } }
                    single {
                        AdManager(listOf(admob), get(), get(), get(), CoroutineScope(Dispatchers.Unconfined))
                    }
                }
                modules(appModule, fakes)
            }
        }

        override fun after() = stopKoin()
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    // Koin has to run before the activity starts.
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(koin).around(compose)

    @Test
    fun `the ad is over the splash, and turning the phone shows no second one`() {
        compose.onNodeWithText(TAGLINE).assertExists()
        assertEquals(1, admob.showCount)

        compose.activityRule.scenario.recreate()
        compose.onNodeWithText(TAGLINE).assertExists()
        assertEquals(1, admob.showCount)
        assertEquals("no video during the splash", 0, admob.preloaded.count { it.format == AdFormat.REWARDED })

        compose.runOnUiThread {
            admob.finish()
            admob.finish()
        }
        compose.onNodeWithText(HOME).assertExists()
        assertEquals(1, admob.preloaded.count { it.format == AdFormat.REWARDED })

        compose.activityRule.scenario.recreate()
        compose.onNodeWithText(HOME).assertExists()
        assertEquals(1, admob.showCount)
        assertEquals(1, analytics.named("ad_show").size)
        assertEquals(
            listOf(ScreenName.SPLASH, ScreenName.HOME),
            analytics.events.filterIsInstance<AnalyticsEvent.ScreenView>().map { it.screen },
        )
    }
}
