package com.hdt.habittracker.feature.settings

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.Window
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.WindowCompat
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.domain.ThemeMode
import com.hdt.habittracker.domain.TimeOfDay
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Screen 16 in the real activity, on a device in the light theme. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-notnight")
class SettingsFlowTest {

    private val clock =
        FakeClock(Instant.parse("2027-01-20T17:00:00Z"), ZoneId.of("America/New_York"))
    private val settings = FakeSettingsRepository()
    private val habits = FakeHabitRepository().apply {
        stored.value = listOf(
            Habit(
                id = 1,
                name = "Read",
                emoji = "📖",
                colorIndex = 4,
                timeOfDay = TimeOfDay.MORNING,
                sortOrder = 0,
                createdDate = LocalDate.of(2027, 1, 10),
            ),
        )
    }

    private val koin = object : ExternalResource() {
        override fun before() {
            startKoin {
                androidContext(RuntimeEnvironment.getApplication())
                val fakes = module {
                    single<Clock> { clock }
                    single<HabitRepository> { habits }
                    single<CheckInRepository> { FakeCheckInRepository(clock) }
                    single<OnboardingRepository> { FakeOnboardingRepository() }
                    single<HomeNoticeRepository> { FakeHomeNoticeRepository() }
                    single<SettingsRepository> { settings }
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
    fun `the switch turns all reminders off and on`() {
        openSettings()
        compose.onNodeWithText("Reminders").assertIsOn()

        compose.onNodeWithText("Reminders").performClick()
        compose.onNodeWithText("Reminders").assertIsOff()
        assertEquals(false, settings.settings.value.remindersOn)

        compose.onNodeWithText("Reminders").performClick()
        compose.onNodeWithText("Reminders").assertIsOn()
    }

    @Test
    fun `the chosen theme applies at once, to the system bars too`() {
        openSettings()
        compose.onNodeWithText("System").assertIsSelected()
        assertDarkIcons(true) { compose.activity.window }
        render("settings-light")

        compose.onNodeWithText("Dark").performClick()
        compose.onNodeWithText("Dark").assertIsSelected()
        assertEquals(ThemeMode.DARK, settings.settings.value.theme)
        assertDarkIcons(false) { compose.activity.window }
        render("settings-dark")

        compose.onNodeWithText("Light").performClick()
        compose.onNodeWithText("Light").assertIsSelected()
        assertDarkIcons(true) { compose.activity.window }
    }

    @Test
    @Config(qualifiers = "night")
    fun `the light theme also wins on a device in the dark theme`() {
        openSettings()
        assertDarkIcons(false) { compose.activity.window }

        compose.onNodeWithText("Light").performClick()

        compose.onNodeWithText("Light").assertIsSelected()
        assertDarkIcons(true) { compose.activity.window }
    }

    @Test
    fun `a sheet follows the chosen theme`() {
        openSettings()
        compose.onNodeWithText("Dark").performClick()
        compose.onNodeWithContentDescription("Back").performClick()

        compose.onNodeWithText("1 freeze").performClick()

        compose.onNodeWithText("Freezes save your streak").assertExists()
        assertDarkIcons(false) { checkNotNull(ShadowDialog.getLatestDialog().window) }
    }

    @Test
    fun `an empty archive has its own message, and back leads through Settings to Home`() {
        openSettings()

        compose.onNodeWithText("Archived habits").performClick()
        compose.onNodeWithText("Nothing archived").assertExists()
        compose.onNodeWithText("Habits you put away will wait here.").assertExists()

        pressBack()
        compose.onNodeWithText("Privacy policy").assertExists()
        pressBack()
        compose.onNodeWithText("0 of 1 done").assertExists()
    }

    @Test
    fun `privacy policy opens the browser`() {
        val app = RuntimeEnvironment.getApplication()
        val browser = ComponentName("com.example.browser", "Browser")
        shadowOf(app.packageManager).addActivityIfNotPresent(browser)
        shadowOf(app.packageManager).addIntentFilterForActivity(
            browser,
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme("https")
            },
        )
        openSettings()

        compose.onNodeWithText("Privacy policy").performScrollTo().performClick()

        compose.runOnIdle {
            val intent = shadowOf(app).nextStartedActivity
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals("https", intent.data?.scheme)
        }
    }

    @Test
    fun `shows the version but nothing of the paywall`() {
        openSettings()

        compose.onNodeWithText("Version 1.0").assertExists()
        compose.onNodeWithText("Get Plus", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Restore purchase", substring = true).assertDoesNotExist()
    }

    private fun openSettings() {
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Privacy policy").assertExists()
    }

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    }

    private fun assertDarkIcons(expected: Boolean, window: () -> Window) = compose.runOnIdle {
        val controller = WindowCompat.getInsetsController(window(), window().decorView)
        assertEquals("status bar", expected, controller.isAppearanceLightStatusBars)
        assertEquals("navigation bar", expected, controller.isAppearanceLightNavigationBars)
    }

    /** For looking at: build/renders in the app module. */
    private fun render(name: String) = compose.runOnIdle {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val file = File("build/renders/$name.png").apply { parentFile?.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(file.length() > 0)
    }
}
