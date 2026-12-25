package com.hdt.habittracker.feature.onboarding

import android.app.Application
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.core.ads.noAds
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.domain.TimeOfDay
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

/** The real activity from the first start to Home, on repositories kept in memory. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp")
class OnboardingFlowTest {

    private val clock = FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York"))
    private val habits = FakeHabitRepository()
    private val checkIns = FakeCheckInRepository(clock)
    private val onboarding = FakeOnboardingRepository(done = false)

    private val koin = object : ExternalResource() {
        override fun before() {
            startKoin {
                androidContext(RuntimeEnvironment.getApplication())
                val fakes = module {
                    single<Clock> { clock }
                    single<HabitRepository> { habits }
                    single<CheckInRepository> { checkIns }
                    single<OnboardingRepository> { onboarding }
                    single<HomeNoticeRepository> { FakeHomeNoticeRepository() }
                    single<SettingsRepository> { FakeSettingsRepository() }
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
    fun `from the goal to the first check-in and home`() {
        tap("Sleep better")
        compose.onNodeWithText("Sleep better").assertIsSelected()
        tap("Continue")

        compose.onNodeWithText("No screens before bed").assertIsOn()
        compose.onNodeWithText("Dim the lights").assertIsOff()
        tap("Write down tomorrow's plan")
        assertTrue(habits.stored.value.isEmpty())
        assertFalse(onboarding.isDone.value)
        tap("Start with 2 habits")

        compose.onNodeWithText("Do it right now").assertExists()
        compose.onNodeWithText("No screens before bed").assertExists()
        assertEquals(
            listOf("No screens before bed", "Write down tomorrow's plan"),
            habits.stored.value.map { it.name },
        )
        assertEquals(listOf(0, 1), habits.stored.value.map { it.sortOrder })
        assertEquals(TimeOfDay.EVENING, habits.stored.value.first().timeOfDay)
        assertTrue(onboarding.isDone.value)
        tap("I did it")

        compose.onNodeWithText("Your streak has started").assertExists()
        compose.onNodeWithText("1").assertExists()
        assertEquals(habits.stored.value.first().id, checkIns.stored.value.single().habitId)
        tap("See my habits")

        compose.onNodeWithText("1 of 2 done").assertExists()
    }

    @Test
    fun `skipping the goal opens an empty home and never asks again`() {
        tap("Skip")

        compose.onNodeWithText("Add your first habit").assertExists()
        assertTrue(onboarding.isDone.value)
        assertTrue(habits.stored.value.isEmpty())
    }

    @Test
    fun `skipping the habits stores none of them`() {
        tap("Continue")
        tap("Skip")

        compose.onNodeWithText("Add your first habit").assertExists()
        assertTrue(onboarding.isDone.value)
        assertTrue(habits.stored.value.isEmpty())
    }

    @Test
    fun `needs at least one habit`() {
        tap("Continue")
        tap("Drink a glass of water")
        compose.onNodeWithText("Pick at least 1 habit").assertIsNotEnabled()

        tap("Take a short walk")
        compose.onNodeWithText("Start with 1 habit").assertIsEnabled()
    }

    @Test
    fun `back from the habits returns to the goal and another goal starts over`() {
        tap("Continue")
        tap("Stretch for 2 minutes")
        pressBack()
        tap("Stress less")
        tap("Continue")

        compose.onNodeWithText("5 deep breaths").assertIsOn()
        compose.onNodeWithText("Start with 1 habit").assertExists()
    }

    @Test
    fun `back from the first check-in opens home`() {
        tap("Continue")
        tap("Start with 1 habit")
        compose.onNodeWithText("Do it right now").assertExists()
        pressBack()

        compose.onNodeWithText("0 of 1 done").assertExists()
    }

    @Test
    fun `back from the started streak opens home`() {
        tap("Continue")
        tap("Start with 1 habit")
        tap("I did it")
        compose.onNodeWithText("Your streak has started").assertExists()
        pressBack()

        compose.onNodeWithText("1 of 1 done").assertExists()
    }

    @Test
    fun `later opens home without a check-in`() {
        tap("Continue")
        tap("Start with 1 habit")
        tap("I'll do it later")

        compose.onNodeWithText("0 of 1 done").assertExists()
        assertTrue(checkIns.stored.value.isEmpty())
    }

    @Test
    fun `the step survives a new activity`() {
        tap("Focus better")
        tap("Continue")
        compose.onNodeWithContentDescription("Step 2 of 3").assertExists()
        compose.activityRule.scenario.recreate()

        compose.onNodeWithText("Plan top 3 tasks").assertIsOn()
    }

    private fun tap(text: String) {
        val node = compose.onNodeWithText(text)
        // Buttons at the bottom are outside the scrolling part.
        runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    private fun pressBack() =
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
}
