package com.hdt.habittracker.feature.habitform

import android.app.Application
import android.provider.Settings
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.core.notification.setNotificationsAllowed
import com.hdt.habittracker.core.ads.noAds
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.domain.TimeOfDay
import java.time.LocalDate
import java.time.LocalTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** The real activity with the form opened from Home, on repositories kept in memory. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp")
class HabitFormFlowTest {

    private val habits = FakeHabitRepository()

    private val koin = object : ExternalResource() {
        override fun before() {
            // Asking for the permission is tested in ReminderFlowTest.
            setNotificationsAllowed(true)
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

    @Test
    fun `creates a habit and returns to home`() {
        openNewHabit()

        name().performTextInput("Read 2 pages")
        compose.onNodeWithText("Change emoji").performScrollTo().performClick()
        compose.onNodeWithText("📖").performClick()
        compose.onNodeWithText("📖").assertExists() // The sheet closed itself: one node is left.
        compose.onNodeWithContentDescription("Orange").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Orange").assertIsSelected()
        compose.onNodeWithText("Evening").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Reminder").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Reminder").assertIsOn()
        compose.onNodeWithText("Save habit").performScrollTo().performClick()

        compose.onNodeWithText("0 of 1 done").assertExists()
        val habit = habits.stored.value.single()
        assertEquals("Read 2 pages", habit.name)
        assertEquals("📖", habit.emoji)
        assertEquals(4, habit.colorIndex)
        assertEquals(TimeOfDay.EVENING, habit.timeOfDay)
        assertEquals(LocalTime.of(8, 0), habit.reminderTime)
    }

    @Test
    fun `an empty name shows an error and stays on the form`() {
        openNewHabit()

        compose.onNodeWithText("Save habit").performScrollTo().performClick()

        compose.onNodeWithText("Give your habit a name").assertExists()
        assertTrue(habits.stored.value.isEmpty())
    }

    @Test
    fun `leaves at once when nothing changed`() {
        openNewHabit()

        pressBack()

        compose.onNodeWithText("Leave without saving?").assertDoesNotExist()
        compose.onNodeWithText("Write your own").assertExists()
        pressBack()
        compose.onNodeWithText("Add your first habit").assertExists()
    }

    @Test
    fun `both back buttons ask before dropping changes`() {
        openNewHabit()
        name().performTextInput("Read")

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("Read").assertExists()

        pressBack()
        compose.onNodeWithText("Discard changes").performClick()

        compose.onNodeWithText("Write your own").assertExists()
        pressBack()
        compose.onNodeWithText("Add your first habit").assertExists()
        assertTrue(habits.stored.value.isEmpty())

        // A discarded form does not come back.
        openNewHabit()
        compose.onNodeWithText("Read").assertDoesNotExist()
    }

    @Test
    fun `edits a stored habit`() {
        habits.stored.value = listOf(stored)
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithContentDescription("Edit").performClick()
        compose.onNodeWithText("Edit habit").assertExists()

        name().performTextReplacement("Read 2 pages")
        compose.onNodeWithText("Save changes").performScrollTo().performClick()

        compose.onNodeWithText("Read 2 pages").assertExists()
        compose.onNodeWithText("Streak now").assertExists()
        assertEquals(listOf(stored.copy(name = "Read 2 pages")), habits.stored.value)
    }

    @Test
    fun `keeps the input when the activity is recreated`() {
        openNewHabit()
        name().performTextInput("Read")

        compose.activityRule.scenario.recreate()

        compose.onNodeWithText("Read").assertExists()
    }

    @Test
    fun `the time picker follows the 12 hour clock of the device`() {
        setHourFormat("12")
        openTimePicker()

        compose.onNodeWithText("AM").assertExists()
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("8:00 AM").assertExists()
    }

    @Test
    fun `the time picker follows the 24 hour clock of the device`() {
        setHourFormat("24")
        openTimePicker()

        compose.onNodeWithText("AM").assertDoesNotExist()
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("08:00").assertExists()
    }

    /** Needs the real emoji font. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `an emoji from the keyboard is used and shown as selected`() {
        openEmojiInput()
        emojiField().assertIsFocused()

        emojiField().performTextInput("🎸a")
        compose.onNodeWithText("Use this emoji").performClick()
        compose.onNodeWithText("Use one emoji").assertExists()
        assertTrue(ShadowDialog.getLatestDialog().isShowing)

        emojiField().performTextReplacement("🎸")
        compose.onNodeWithText("Use one emoji").assertDoesNotExist()
        compose.onNodeWithText("Use this emoji").performClick()
        compose.onNodeWithText("Use this emoji").assertDoesNotExist()

        compose.onNodeWithText("🎸").assertExists()
        compose.onNodeWithText("Change emoji").performScrollTo().performClick()
        compose.onNode(hasText("🎸") and isSelected()).assertExists()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `an emoji the device cannot draw is rejected`() {
        openEmojiInput()

        // A well formed flag of a country that does not exist.
        emojiField().performTextInput("🇽🇽")
        compose.onNodeWithText("Use this emoji").performClick()

        compose.onNodeWithText("Use one emoji").assertExists()
    }

    @Test
    fun `back from the emoji field returns to the grid`() {
        openEmojiInput()
        emojiField().assertIsFocused()

        @Suppress("DEPRECATION")
        compose.runOnUiThread { ShadowDialog.getLatestDialog().onBackPressed() }

        emojiField().assertDoesNotExist()
        compose.onNodeWithText("📖").assertExists()
    }

    /** The sheet has a window of its own, the setting of the activity does not reach it. */
    @Test
    @Config(qualifiers = "+night")
    fun `the system draws no scrim over the emoji sheet behind the navigation buttons`() {
        openNewHabit()
        compose.onNodeWithText("Change emoji").performScrollTo().performClick()
        compose.onNodeWithText("📖").assertExists()

        val window = ShadowDialog.getLatestDialog()?.window ?: compose.activity.window

        assertFalse(window.isNavigationBarContrastEnforced)
    }

    private fun openNewHabit() {
        compose.onNodeWithText("Add your first habit").performScrollTo().performClick()
        compose.onNodeWithText("Write your own").performClick()
        compose.onNodeWithText("New habit").assertExists()
    }

    private fun openEmojiInput() {
        openNewHabit()
        compose.onNodeWithText("Change emoji").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Use your own emoji").performClick()
    }

    private fun emojiField() = compose.onNodeWithContentDescription("Pick one from your keyboard")

    private fun openTimePicker() {
        openNewHabit()
        compose.onNodeWithText("Off").performScrollTo().performClick()
    }

    private fun name() = compose.onNode(hasSetTextAction())

    private fun pressBack() =
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    private fun setHourFormat(hours: String) {
        Settings.System.putString(
            RuntimeEnvironment.getApplication().contentResolver,
            Settings.System.TIME_12_24,
            hours,
        )
    }

    private val stored = Habit(
        id = 1,
        name = "Read",
        emoji = "📖",
        colorIndex = 4,
        timeOfDay = TimeOfDay.EVENING,
        sortOrder = 0,
        createdDate = LocalDate.of(2026, 12, 1),
    )
}
