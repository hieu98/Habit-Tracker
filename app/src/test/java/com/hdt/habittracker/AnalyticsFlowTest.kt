package com.hdt.habittracker

import android.app.Application
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.ads.noAds
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.data.MockBillingRepository
import com.hdt.habittracker.domain.BillingRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.PaywallTrigger
import com.hdt.habittracker.domain.PlusPlan
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.CheckInFrom
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.Goal
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.HabitSource
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.ScreenName
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.domain.UserProperty
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

/** What a new user sends, from the first start on, with the real activity. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp")
class AnalyticsFlowTest {

    private val clock = FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York"))
    private val habits = FakeHabitRepository()
    private val checkIns = FakeCheckInRepository(clock)
    private val analytics = FakeAnalytics()

    private val koin = object : ExternalResource() {
        override fun before() {
            startKoin {
                androidContext(RuntimeEnvironment.getApplication())
                val fakes = module {
                    single<Clock> { clock }
                    single<HabitRepository> { habits }
                    single<CheckInRepository> { checkIns }
                    single<OnboardingRepository> { FakeOnboardingRepository(done = false) }
                    single<HomeNoticeRepository> { FakeHomeNoticeRepository() }
                    single<SettingsRepository> { FakeSettingsRepository() }
                    single<Analytics> { analytics }
                    // In memory, so that the paywall does not wait for a file.
                    single<BillingRepository> {
                        MockBillingRepository(InMemoryPreferences(), clock, CoroutineScope(Dispatchers.Unconfined))
                    }
                }
                modules(appModule, noAds, fakes)
            }
        }

        override fun after() = stopKoin()
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    // Koin has to run before the activity starts.
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(koin).around(compose)

    @Test
    fun `the whole way sends every event once and never the name of a habit`() {
        tap("Sleep better")
        tap("Continue")
        tap("Start with 1 habit")
        tap("I did it")
        tap("See my habits")
        closePaywall()

        compose.onNodeWithContentDescription("Add a habit").performClick()
        tap("Write your own")
        compose.onNode(hasSetTextAction()).performTextInput(SECRET)
        tap("Save habit")
        compose.onNodeWithContentDescription(SECRET).performScrollTo().performClick()
        compose.waitForIdle()
        tap("Close")
        tap(SECRET)
        compose.onNodeWithContentDescription("More options").performClick()
        tap("Archive")
        compose.onNodeWithText("1 of 1 done").assertExists()

        assertEquals(
            listOf(
                AnalyticsEvent.OnboardingStart,
                AnalyticsEvent.OnboardingGoal(Goal.SLEEP),
                AnalyticsEvent.HabitCreated(HabitSource.ONBOARDING, hasReminder = false, activeCount = 1),
                AnalyticsEvent.CheckedIn(CheckInFrom.ONBOARDING, streak = 1, isFirstToday = true),
                AnalyticsEvent.AllDone(habitCount = 1, streak = 1),
                AnalyticsEvent.OnboardingDone(habitCount = 1, checkedIn = true),
                AnalyticsEvent.PaywallView(PaywallTrigger.ONBOARDING, listOf(PlusPlan.YEARLY, PlusPlan.MONTHLY)),
                AnalyticsEvent.HabitCreated(HabitSource.CUSTOM, hasReminder = false, activeCount = 2),
                AnalyticsEvent.CheckedIn(CheckInFrom.HOME, streak = 1, isFirstToday = false),
                AnalyticsEvent.HabitArchived(ageDays = 0),
            ),
            // The seconds of paywall_close are real time, so it is checked on its own.
            analytics.events.filter {
                it !is AnalyticsEvent.ScreenView && it !is AnalyticsEvent.PaywallClose
            },
        )
        assertEquals(
            listOf(PaywallTrigger.ONBOARDING),
            analytics.events.filterIsInstance<AnalyticsEvent.PaywallClose>().map { it.trigger },
        )
        assertEquals(
            listOf(
                ScreenName.SPLASH,
                ScreenName.ONBOARDING,
                ScreenName.HOME,
                ScreenName.TEMPLATES,
                ScreenName.HABIT_FORM,
                ScreenName.HOME,
                ScreenName.HABIT_DETAIL,
                ScreenName.HOME,
            ),
            analytics.events.filterIsInstance<AnalyticsEvent.ScreenView>().map { it.screen },
        )
        assertTrue(UserProperty.CurrentGoal(Goal.SLEEP) in analytics.properties)

        val names = habits.stored.value.map { it.name }
        assertTrue(SECRET in names)
        val sent = analytics.events.map { "${it.name} ${it.params}" } +
            analytics.properties.map { "${it.name} ${it.value}" }
        names.forEach { name -> assertFalse(sent.any { name in it }) }
    }

    @Test
    fun `a habit from a template and a deleted habit`() {
        tap("Continue")
        tap("Skip")
        tap("Add your first habit")
        tap("Drink a glass of water")
        tap("Save habit")
        clock.now = Instant.parse("2027-01-06T18:00:00Z")
        tap("Drink a glass of water")
        compose.onNodeWithContentDescription("More options").performClick()
        tap("Delete")
        tap("Delete habit")

        assertEquals(
            listOf(
                AnalyticsEvent.OnboardingStart,
                AnalyticsEvent.OnboardingGoal(Goal.HEALTH),
                AnalyticsEvent.OnboardingSkip(step = 2),
                AnalyticsEvent.HabitCreated(HabitSource.TEMPLATE, hasReminder = false, activeCount = 1),
                AnalyticsEvent.HabitDeleted(ageDays = 0),
            ),
            analytics.events.filter { it !is AnalyticsEvent.ScreenView },
        )
    }

    @Test
    fun `skipping the check-in still ends the onboarding, and turning the phone sends nothing`() {
        compose.activityRule.scenario.recreate()
        tap("Continue")
        compose.activityRule.scenario.recreate()
        tap("Stretch for 2 minutes")
        tap("Start with 2 habits")
        tap("I'll do it later")
        closePaywall()

        assertEquals(1, analytics.named("onboarding_start").size)
        assertEquals(
            listOf(AnalyticsEvent.OnboardingDone(habitCount = 2, checkedIn = false)),
            analytics.named("onboarding_done"),
        )
        assertEquals(
            listOf(1, 2),
            analytics.events.filterIsInstance<AnalyticsEvent.HabitCreated>().map { it.activeCount },
        )
        assertEquals(
            listOf(ScreenName.SPLASH, ScreenName.ONBOARDING, ScreenName.HOME),
            analytics.events.filterIsInstance<AnalyticsEvent.ScreenView>().map { it.screen },
        )
    }

    private fun closePaywall() {
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()
    }

    private fun tap(text: String) {
        val node = compose.onNodeWithText(text)
        // Not everything is inside a part that scrolls.
        runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    private companion object {
        const val SECRET = "Call my therapist"
    }
}
