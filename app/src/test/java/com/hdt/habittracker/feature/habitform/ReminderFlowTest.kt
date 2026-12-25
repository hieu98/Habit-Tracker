package com.hdt.habittracker.feature.habitform

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.core.notification.FakeDevice
import com.hdt.habittracker.core.notification.setNotificationsAllowed
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.core.ads.noAds
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.domain.TimeOfDay
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Screens 18, 27 and 28 in the real activity, and what the open app does to alarms and
 * notifications. It is Friday, Dec 4, 2026, 7:00 AM in New York (12:00 UTC).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp")
class ReminderFlowTest {

    private val clock = FakeClock(Instant.parse("2026-12-04T12:00:00Z"), ZoneId.of("America/New_York"))
    private val habits = FakeHabitRepository()
    private val device = FakeDevice(clock)

    private val koin = object : ExternalResource() {
        override fun before() {
            setNotificationsAllowed(false)
            startKoin {
                androidContext(RuntimeEnvironment.getApplication())
                val fakes = module {
                    single<Clock> { clock }
                    single<HabitRepository> { habits }
                    single<CheckInRepository> { FakeCheckInRepository(clock) }
                    single<OnboardingRepository> { FakeOnboardingRepository() }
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
    fun `saving a habit without a reminder asks for nothing`() {
        openNewHabit()
        compose.onNode(hasSetTextAction()).performTextInput("Read")

        compose.onNodeWithText("Save habit").performScrollTo().performClick()

        compose.onNodeWithText("0 of 1 done").assertExists()
        assertNull(requestedPermissions())
    }

    @Test
    fun `the explanation comes before the Android dialog and allowing turns the reminder on`() {
        openNewHabit()
        compose.onNode(hasSetTextAction()).performTextInput("Read")

        reminder().performScrollTo().performClick()
        compose.onNodeWithText("Get a nudge at 8 AM?").assertExists()
        compose.onNodeWithText("Skipped once you've checked in.").assertExists()
        assertNull(requestedPermissions())

        compose.onNodeWithText("Turn on reminders").performClick()
        answerPermissionDialog(allow = true)

        compose.onNodeWithText("Turn on reminders").assertDoesNotExist()
        reminder().assertIsOn()
        compose.onNodeWithText("Save habit").performScrollTo().performClick()
        compose.waitUntil(5_000) { Instant.parse("2026-12-04T13:00:00Z") in device.alarmTimes }
        assertEquals(LocalTime.of(8, 0), habits.stored.value.single().reminderTime)
    }

    @Test
    fun `Not now closes the explanation and leaves the reminder off`() {
        openNewHabit()
        reminder().performScrollTo().performClick()

        compose.onNodeWithText("Not now").performClick()

        compose.onNodeWithText("Turn on reminders").assertDoesNotExist()
        reminder().assertIsOff()
        assertNull(requestedPermissions())
    }

    @Test
    fun `picking a time is also turning the reminder on so it explains first`() {
        openNewHabit()
        compose.onNodeWithText("Off").performScrollTo().performClick()

        compose.onNodeWithText("OK").performClick()

        compose.onNodeWithText("Turn on reminders").assertExists()
        assertNull(requestedPermissions())
    }

    @Test
    fun `after a refusal the reminder is off and the habit can still be saved`() {
        openNewHabit()
        compose.onNode(hasSetTextAction()).performTextInput("Read")

        refuseNotifications()

        reminder().assertIsOff()
        compose.onNodeWithText("Notifications are off", substring = true).assertExists()
        compose.onNodeWithText("Save habit").performScrollTo().performClick()
        compose.onNodeWithText("0 of 1 done").assertExists()
        assertEquals("Read", habits.stored.value.single().name)
    }

    @Test
    fun `Open settings opens the notification page and coming back allowed turns the reminder on`() {
        openNewHabit()
        refuseNotifications()

        compose.onNodeWithText("Open settings", substring = true).performScrollTo().performClick()
        compose.waitForIdle()

        val app = RuntimeEnvironment.getApplication()
        // The permission dialog was started too, so look the page up instead of relying on the order.
        val settings = generateSequence { shadowOf(app).nextStartedActivity }
            .single { it.action == Settings.ACTION_APP_NOTIFICATION_SETTINGS }
        assertEquals(app.packageName, settings.getStringExtra(Settings.EXTRA_APP_PACKAGE))

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        setNotificationsAllowed(true)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        compose.onNodeWithText("Notifications are off", substring = true).assertDoesNotExist()
        reminder().assertIsOn()
    }

    /** Notifications need no permission there. */
    @Test
    @Config(sdk = [30])
    fun `Android 12 and older turn the reminder on without asking`() {
        setNotificationsAllowed(true)
        openNewHabit()

        reminder().performScrollTo().performClick()

        reminder().assertIsOn()
        compose.onNodeWithText("Turn on reminders").assertDoesNotExist()
        assertNull(requestedPermissions())
    }

    @Test
    fun `turning the reminder off cancels its alarm`() {
        openHomeWithScheduledHabit()

        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithContentDescription("Edit").performClick()
        reminder().performScrollTo().performClick()
        reminder().assertIsOff()
        compose.onNodeWithText("Save changes").performScrollTo().performClick()

        compose.waitUntil(5_000) { Instant.parse("2026-12-04T13:00:00Z") !in device.alarmTimes }
    }

    @Test
    fun `checking in on Home removes the notification`() {
        openHomeWithScheduledHabit()
        device.settle() // The boot broadcast has to arrive before the clock moves on.
        device.fireAlarmsDueAt(Instant.parse("2026-12-04T13:00:00Z"))
        // Unlike compose.waitUntil, this runs the main looper, which is what delivers broadcasts.
        device.await("the notification") { device.notifications.isNotEmpty() }

        compose.onNodeWithContentDescription("Read").performClick()

        compose.waitUntil(5_000) { device.notifications.isEmpty() }
    }

    private fun openHomeWithScheduledHabit() {
        setNotificationsAllowed(true)
        habits.stored.value = listOf(
            Habit(
                id = 1,
                name = "Read",
                emoji = "📖",
                colorIndex = 4,
                timeOfDay = TimeOfDay.MORNING,
                reminderTime = LocalTime.of(8, 0),
                sortOrder = 0,
                createdDate = LocalDate.of(2026, 12, 1),
            ),
        )
        compose.onNodeWithText("Read").assertExists()
        device.broadcast(Intent.ACTION_BOOT_COMPLETED)
        compose.waitUntil(5_000) { Instant.parse("2026-12-04T13:00:00Z") in device.alarmTimes }
    }

    private fun openNewHabit() {
        compose.onNodeWithText("Add your first habit").performScrollTo().performClick()
        compose.onNodeWithText("Write your own").performClick()
        compose.onNodeWithText("New habit").assertExists()
    }

    private fun refuseNotifications() {
        reminder().performScrollTo().performClick()
        compose.onNodeWithText("Turn on reminders").performClick()
        answerPermissionDialog(allow = false)
    }

    private fun reminder() = compose.onNodeWithContentDescription("Reminder")

    /** Null while the app has not opened the dialog of Android. */
    private fun requestedPermissions(): List<String>? {
        compose.waitForIdle()
        return shadowOf(compose.activity).lastRequestedPermission?.requestedPermissions?.toList()
    }

    /** Robolectric records the request but draws no dialog, so the answer is sent by hand. */
    @Suppress("DEPRECATION")
    private fun answerPermissionDialog(allow: Boolean) {
        compose.waitUntil(5_000) { shadowOf(compose.activity).lastRequestedPermission != null }
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), requestedPermissions())
        val request = shadowOf(compose.activity).lastRequestedPermission
        compose.runOnUiThread {
            setNotificationsAllowed(allow)
            compose.activity.onRequestPermissionsResult(
                request.requestCode,
                request.requestedPermissions,
                intArrayOf(
                    if (allow) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED,
                ),
            )
        }
        compose.waitForIdle()
    }
}
