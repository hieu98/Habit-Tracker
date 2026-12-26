package com.hdt.habittracker.feature.splash

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.Lifecycle
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.network.NetworkStatus
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.CheckIn
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.ScreenName
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.domain.TimeOfDay
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val TAGLINE = "Miss a day. Keep your streak."
private const val HOME = "Add your first habit"
private const val FREEZE_BANNER = "A freeze saved your 10-day streak"

/** SPEC-MONETIZATION 3.5: the ad between the splash and Home, with the real activity. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppOpenAdFlowTest {

    private val admob = FakeAdNetwork()
    private val analytics = FakeAnalytics()

    /** Wednesday noon. */
    private val clock = FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York"))
    private val habits = FakeHabitRepository()
    private val checkIns = FakeCheckInRepository(clock)

    private val koin = object : ExternalResource() {
        override fun before() {
            startKoin {
                androidContext(RuntimeEnvironment.getApplication())
                val fakes = module {
                    single<Clock> { clock }
                    single<HabitRepository> { habits }
                    single<CheckInRepository> { checkIns }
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
                    single<com.hdt.habittracker.core.ads.ConsentSdk> { com.hdt.habittracker.core.ads.FakeConsentSdk() }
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

    private fun screenViews() =
        analytics.events.filterIsInstance<AnalyticsEvent.ScreenView>().map { it.screen }

    private fun videoCount() = admob.preloaded.count { it.format == AdFormat.REWARDED }

    /** The ad opens by itself in the fake network, and stays until [FakeAdNetwork.finish]. */
    private fun assertHomeIsBehindTheAd() {
        // The splash starts in a LaunchedEffect, which has not run yet when the activity opens.
        compose.waitForIdle()
        assertEquals(1, admob.showCount)
        compose.onNodeWithText(TAGLINE).assertDoesNotExist()
        compose.onNodeWithText(HOME).assertExists()
    }

    private fun closeAd() {
        compose.runOnUiThread {
            admob.finish()
            admob.finish()
        }
        compose.waitForIdle()
    }

    @Test
    fun `Home is behind the ad as soon as it shows, and turning the phone shows no second ad`() {
        assertHomeIsBehindTheAd()

        compose.activityRule.scenario.recreate()
        assertHomeIsBehindTheAd()

        closeAd()
        assertHomeIsBehindTheAd()

        compose.activityRule.scenario.recreate()
        assertHomeIsBehindTheAd()
        assertEquals(1, analytics.named("ad_show").size)
    }

    @Test
    fun `the screen view of Home and the load of the video wait until the ad is closed`() {
        assertHomeIsBehindTheAd()
        assertEquals(listOf(ScreenName.SPLASH), screenViews())
        assertEquals("no video while the ad is open", 0, videoCount())

        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertEquals(listOf(ScreenName.SPLASH), screenViews())
        assertEquals("no video while the ad is open", 0, videoCount())

        closeAd()
        assertEquals(listOf(ScreenName.SPLASH, ScreenName.HOME), screenViews())
        assertEquals(1, videoCount())
    }

    @Test
    fun `a freeze banner waits until the ad is closed`() {
        assertHomeIsBehindTheAd()
        // Ten days up to Sunday, Monday missed, Tuesday done.
        val doneDays = List(10) { LocalDate.of(2026, 12, 25).plusDays(it.toLong()) } + LocalDate.of(2027, 1, 5)
        compose.runOnUiThread {
            checkIns.stored.value = doneDays.map {
                CheckIn(
                    habitId = 1,
                    localDate = it,
                    zoneId = clock.zone.id,
                    instant = it.atTime(12, 0).atZone(clock.zone).toInstant(),
                )
            }
            habits.stored.value = listOf(
                Habit(
                    id = 1,
                    name = "Read",
                    emoji = "📖",
                    colorIndex = 4,
                    timeOfDay = TimeOfDay.MORNING,
                    sortOrder = 0,
                    createdDate = LocalDate.of(2026, 12, 20),
                ),
            )
        }

        compose.onNodeWithText(FREEZE_BANNER).assertDoesNotExist()
        assertEquals("nobody has seen the banner", 0, analytics.named("freeze_used").size)

        closeAd()
        compose.onNodeWithText(FREEZE_BANNER).assertExists()
        assertEquals(1, analytics.named("freeze_used").size)
    }

    @Test
    fun `Home does not wait forever for an SDK that never reports the close`() {
        assertHomeIsBehindTheAd()

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
        compose.waitForIdle()

        assertEquals(listOf(ScreenName.SPLASH, ScreenName.HOME), screenViews())
    }
}
