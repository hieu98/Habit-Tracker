package com.hdt.habittracker.feature.templates

import android.app.Application
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.hdt.habittracker.MainActivity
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

/** The real activity from Home through the templates to the form, on repositories kept in memory. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp")
class TemplatesFlowTest {

    private val habits = FakeHabitRepository()

    private val koin = object : ExternalResource() {
        override fun before() {
            startKoin {
                androidContext(RuntimeEnvironment.getApplication())
                val withoutDatabase = module {
                    single<HabitRepository> { habits }
                    single<CheckInRepository> { FakeCheckInRepository(get()) }
                    single<OnboardingRepository> { FakeOnboardingRepository() }
                    single<HomeNoticeRepository> { FakeHomeNoticeRepository() }
                    single<SettingsRepository> { FakeSettingsRepository() }
                }
                modules(appModule, noAds, withoutDatabase)
            }
        }

        override fun after() = stopKoin()
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    // Koin has to run before the activity starts.
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(koin).around(compose)

    private val table = mapOf(
        "Health" to listOf("Drink a glass of water", "Stretch for 2 minutes", "Take a short walk"),
        "Focus" to listOf("Plan top 3 tasks", "Read 2 pages", "Phone away for 10 minutes"),
        "Sleep" to listOf("No screens before bed", "Dim the lights", "Write down tomorrow's plan"),
        "Calm" to listOf("5 deep breaths", "Write one good thing", "Step outside"),
    )

    @Test
    fun `opens on Health and every tab lists only its own templates`() {
        openTemplates()
        tab("Health").assertIsSelected()

        table.keys.forEach { selected ->
            tab(selected).performClick()

            tab(selected).assertIsSelected()
            compose.onNodeWithText("Write your own").assertExists()
            table.forEach { (goal, names) ->
                if (goal != selected) tab(goal).assertIsNotSelected()
                names.forEach {
                    val row = compose.onNodeWithText(it)
                    if (goal == selected) row.assertExists() else row.assertDoesNotExist()
                }
            }
        }
    }

    @Test
    fun `a template fills in the form and is stored`() {
        openTemplates()
        tab("Sleep").performClick()
        compose.onNodeWithText("Write down tomorrow's plan").performScrollTo().performClick()

        compose.onNodeWithText("New habit").assertExists()
        compose.onNode(hasSetTextAction() and hasText("Write down tomorrow's plan")).assertExists()
        compose.onNodeWithText("Evening").assertIsSelected()
        compose.onNodeWithText("Save habit").performScrollTo().performClick()

        compose.onNodeWithText("0 of 1 done").assertExists()
        val habit = habits.stored.value.single()
        assertEquals("Write down tomorrow's plan", habit.name)
        assertEquals("📝", habit.emoji)
        assertEquals(TimeOfDay.EVENING, habit.timeOfDay)
        assertNull(habit.reminderTime)
    }

    @Test
    fun `back from an unchanged template returns to the same tab without asking`() {
        openTemplates()
        tab("Calm").performClick()
        compose.onNodeWithText("Step outside").performScrollTo().performClick()
        compose.onNodeWithText("New habit").assertExists()

        pressBack()

        compose.onNodeWithText("Leave without saving?").assertDoesNotExist()
        tab("Calm").assertIsSelected()

        // The next visit from Home starts on Health again.
        pressBack()
        openTemplates()
        tab("Health").assertIsSelected()
    }

    @Test
    fun `asks before dropping changes to a template`() {
        openTemplates()
        compose.onNodeWithText("Take a short walk").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextInput("!")
        compose.waitForIdle()

        pressBack()

        compose.onNodeWithText("Leave without saving?").assertExists()
    }

    @Test
    fun `write your own opens an empty form`() {
        openTemplates()
        compose.onNodeWithText("Write your own").performClick()

        compose.onNodeWithText("New habit").assertExists()
        compose.onNodeWithText("0/40", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `the open tab and the chosen template survive a new activity`() {
        openTemplates()
        tab("Focus").performClick()
        compose.activityRule.scenario.recreate()
        tab("Focus").assertIsSelected()

        compose.onNodeWithText("Read 2 pages").performScrollTo().performClick()
        compose.activityRule.scenario.recreate()
        compose.onNode(hasSetTextAction() and hasText("Read 2 pages")).assertExists()
    }

    @Test
    fun `the cross returns to home`() {
        openTemplates()
        compose.onNodeWithContentDescription("Close").performClick()

        compose.onNodeWithText("Browse ideas").assertExists()
    }

    private fun openTemplates() {
        compose.onNodeWithText("Browse ideas").performScrollTo().performClick()
        compose.onNodeWithText("Add a habit").assertExists()
    }

    private fun tab(name: String) = compose.onNodeWithText(name)

    private fun pressBack() =
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
}
