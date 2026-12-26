package com.hdt.habittracker.feature.settings

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.view.Window
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.data.MockBillingRepository
import com.hdt.habittracker.domain.BillingRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import com.hdt.habittracker.core.notification.setNotificationsAllowed
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.core.ads.noAds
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
import com.hdt.habittracker.domain.TimeOfDay
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Screen 16 in the real activity. */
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
            setNotificationsAllowed(true)
            startKoin {
                androidContext(RuntimeEnvironment.getApplication())
                val fakes = module {
                    single<Clock> { clock }
                    single<HabitRepository> { habits }
                    single<CheckInRepository> { FakeCheckInRepository(clock) }
                    single<OnboardingRepository> { FakeOnboardingRepository() }
                    single<HomeNoticeRepository> { FakeHomeNoticeRepository() }
                    single<SettingsRepository> { settings }
                    // In memory, so that the card of Plus does not wait for a file.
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
    @Config(qualifiers = "+night")
    fun `on a device in dark mode Settings is light and offers no theme`() {
        openSettings()

        compose.onNodeWithText("Theme").assertDoesNotExist()
        assertDarkIcons { compose.activity.window }
        val screen = render("settings-night") { compose.activity.window }
        // The background reaches both edges of the screen.
        assertEquals("#FFF4F5F8", "#%08X".format(screen.getPixel(2, 2)))
        assertEquals("#FFF4F5F8", "#%08X".format(screen.getPixel(2, screen.height - 3)))
    }

    @Test
    @Config(qualifiers = "+night")
    fun `on a device in dark mode a sheet is light`() {
        compose.onNodeWithText("1 freeze").performClick()
        compose.onNodeWithText("Freezes save your streak").assertExists()

        assertDarkIcons(::dialogWindow)
        assertStaysLight(dialogWindow())
        val screen = render("sheet-night", ::dialogWindow)
        assertEquals("#FFFFFFFF", "#%08X".format(screen.getPixel(2, screen.height - 3)))
    }

    @Test
    @Config(qualifiers = "+night")
    fun `on a device in dark mode dialogs stay light`() {
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Delete this habit?").assertExists()
        assertStaysLight(dialogWindow())
        compose.onNodeWithText("Cancel").performClick()

        compose.onNodeWithContentDescription("Edit").performClick()
        compose.onNodeWithContentDescription("Reminder").performScrollTo().performClick()
        compose.onNodeWithText("8:00 AM", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("OK").assertExists()
        assertStaysLight(dialogWindow())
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
    fun `shows the version and the way to Plus, restoring is on the paywall`() {
        openSettings()

        compose.onNodeWithText("Version 1.0").assertExists()
        compose.onNodeWithText("Get Plus", substring = true).assertExists()
        compose.onNodeWithText("Restore purchase", substring = true).assertDoesNotExist()
    }

    @Test
    fun `with reminders off in Settings the form keeps the time and says so under it`() {
        val note = "Reminders are off in Settings"
        openSettings()
        compose.onNodeWithText("Reminders").performClick()
        compose.onNodeWithText("Reminders").assertIsOff()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithContentDescription("Edit").performClick()

        compose.onNodeWithContentDescription("Reminder").performScrollTo().performClick()

        compose.onNodeWithContentDescription("Reminder").assertIsOn()
        // Unmerged: the lines of the row are separate nodes, so their positions can be compared.
        val time = compose.onNodeWithText("8:00 AM", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val line = compose.onNodeWithText(note, useUnmergedTree = true)
            .assertExists()
            .getUnclippedBoundsInRoot()
        assertTrue("$line is not under $time", line.top >= time.bottom)
    }

    @Test
    fun `with reminders on in Settings the form has no note under the time`() {
        openSettings()
        compose.onNodeWithText("Reminders").assertIsOn()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithContentDescription("Edit").performClick()

        compose.onNodeWithContentDescription("Reminder").performScrollTo().performClick()

        compose.onNodeWithText("8:00 AM", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Reminders are off in Settings", useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun `notifications blocked by Android show a line that opens their page`() {
        leaveAppAndReturn(notificationsAllowed = false)
        openSettings()

        compose.onNodeWithText(BLOCKED).performScrollTo().performClick()
        compose.waitForIdle()

        val app = RuntimeEnvironment.getApplication()
        val page = generateSequence { shadowOf(app).nextStartedActivity }
            .firstOrNull { it.action == Settings.ACTION_APP_NOTIFICATION_SETTINGS }
        assertEquals(app.packageName, page?.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }

    @Test
    fun `the blocked line goes away after coming back with notifications allowed`() {
        leaveAppAndReturn(notificationsAllowed = false)
        openSettings()
        compose.onNodeWithText(BLOCKED).assertExists()

        leaveAppAndReturn(notificationsAllowed = true)

        compose.onNodeWithText("Privacy policy").assertExists()
        compose.onNodeWithText(BLOCKED).assertDoesNotExist()
        compose.onNodeWithText("Reminders").assertIsOn()
    }

    /** What the user can do in the settings of Android while the app is in the background. */
    private fun leaveAppAndReturn(notificationsAllowed: Boolean) {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        setNotificationsAllowed(notificationsAllowed)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }

    private fun openSettings() {
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Privacy policy").assertExists()
    }

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    }

    private fun dialogWindow(): Window = checkNotNull(ShadowDialog.getLatestDialog().window)

    private fun assertDarkIcons(window: () -> Window) = compose.runOnIdle {
        val controller = WindowCompat.getInsetsController(window(), window().decorView)
        assertTrue("status bar", controller.isAppearanceLightStatusBars)
        assertTrue("navigation bar", controller.isAppearanceLightNavigationBars)
    }

    /** Dialogs and sheets have a window and a theme of their own. */
    private fun assertStaysLight(window: Window) = compose.runOnIdle {
        assertFalse("force dark", window.decorView.isForceDarkAllowed)
        assertFalse("scrim behind the buttons", window.isNavigationBarContrastEnforced)
    }

    /** Also for looking at: build/renders in the app module. */
    private fun render(name: String, window: () -> Window): Bitmap = compose.runOnIdle {
        val view = window().decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val file = File("build/renders/$name.png").apply { parentFile?.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap
    }

    private companion object {
        const val BLOCKED = "Notifications are off. Open settings"
    }
}
