package com.hdt.habittracker.core.notification

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.core.ads.noAds
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.CheckIn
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
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Section 5 of docs/SPEC.md without the app being open: broadcasts and alarms go in, alarms and
 * notifications come out. It is Friday, Dec 4, 2026, 7:00 AM in New York (12:00 UTC).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ReminderTest {

    private val clock = FakeClock(Instant.parse("2026-12-04T12:00:00Z"), ZoneId.of("America/New_York"))
    private val habits = FakeHabitRepository()
    private val checkIns = FakeCheckInRepository(clock)
    private val device = FakeDevice(clock)

    @Before
    fun setUp() {
        startProcess()
        setNotificationsAllowed(true)
    }

    private fun startProcess() {
        startKoin {
            androidContext(RuntimeEnvironment.getApplication())
            val fakes = module {
                single<Clock> { clock }
                single<HabitRepository> { habits }
                single<CheckInRepository> { checkIns }
                single<OnboardingRepository> { FakeOnboardingRepository() }
                single<HomeNoticeRepository> { FakeHomeNoticeRepository() }
                single<SettingsRepository> { FakeSettingsRepository() }
            }
            modules(appModule, noAds, fakes)
        }
    }

    @After
    fun tearDown() = stopKoin()

    @Test
    fun `a reboot schedules only habits that are active and have a reminder`() {
        habits.stored.value = listOf(
            habit(id = 1, name = "Archived", at = LocalTime.of(8, 0))
                .copy(archivedAt = Instant.parse("2026-12-03T12:00:00Z")),
            habit(id = 2, name = "Silent", at = null),
            habit(id = 3, name = "Walk", at = LocalTime.of(21, 0)),
        )

        device.broadcast(Intent.ACTION_BOOT_COMPLETED)

        awaitAlarm("2026-12-05T02:00:00Z") // 9 PM in New York.
        device.settle()
        assertFalse(Instant.parse("2026-12-04T13:00:00Z") in device.alarmTimes)
    }

    /** Force stop in Settings, which some phones also do when the app is swiped away. */
    @Test
    fun `opening the app after a force stop schedules the reminder again`() {
        scheduleRead()
        device.settle()
        device.dropAlarms()
        assertEquals(emptyList<Instant>(), device.alarmTimes)
        stopKoin()
        startProcess()

        Robolectric.buildActivity(MainActivity::class.java).use { activity ->
            activity.setup()

            awaitAlarm("2026-12-04T13:00:00Z")
        }
    }

    @Test
    fun `a new time zone moves the reminder to the same local time there`() {
        scheduleRead()

        clock.zoneId = ZoneId.of("America/Los_Angeles")
        device.broadcast(Intent.ACTION_TIMEZONE_CHANGED)

        awaitAlarm("2026-12-04T16:00:00Z")
        assertFalse(Instant.parse("2026-12-04T13:00:00Z") in device.alarmTimes)
    }

    @Test
    fun `setting the clock past the reminder time moves the reminder to tomorrow`() {
        scheduleRead()

        clock.now = Instant.parse("2026-12-04T14:00:00Z")
        device.broadcast(Intent.ACTION_TIME_CHANGED)

        awaitAlarm("2026-12-05T13:00:00Z")
        assertFalse(Instant.parse("2026-12-04T13:00:00Z") in device.alarmTimes)
    }

    @Test
    fun `the next reminder keeps its local time when daylight saving starts`() {
        clock.now = Instant.parse("2027-03-13T12:00:00Z")
        habits.stored.value = listOf(read)
        device.broadcast(Intent.ACTION_BOOT_COMPLETED)
        awaitAlarm("2027-03-13T13:00:00Z")

        device.fireAlarmsDueAt(Instant.parse("2027-03-13T13:00:00Z"))

        awaitAlarm("2027-03-14T12:00:00Z")
    }

    @Test
    fun `the notification shows the habit and its streak and opens the app`() {
        // November 23 to December 3.
        checkIns.stored.value = List(11) { checkIn(LocalDate.of(2026, 11, 23).plusDays(it.toLong())) }

        showReadReminder()

        val notification = device.notifications.single()
        assertEquals("Read", notification.title)
        assertEquals("11 days so far. Keep it going.", notification.text)
        assertTrue(notification.contentIntent.isActivity)
        assertEquals(
            MainActivity::class.java.name,
            shadowOf(notification.contentIntent).savedIntent.component?.className,
        )
    }

    @Test
    fun `only the habit that is not done yet is reminded`() = runTest {
        habits.stored.value = listOf(read, habit(id = 2, name = "Walk", at = LocalTime.of(8, 0)))
        device.broadcast(Intent.ACTION_BOOT_COMPLETED)
        awaitAlarm("2026-12-04T13:00:00Z")
        device.settle() // Both habits may have an alarm of their own.
        checkIns.checkIn(habitId = 1)

        device.fireAlarmsDueAt(Instant.parse("2026-12-04T13:00:00Z"))

        device.await("the reminder of Walk") { device.notifications.isNotEmpty() }
        device.settle()
        assertEquals(listOf("Walk"), device.notifications.map { it.title })
    }

    @Test
    fun `Done checks in and removes the notification without opening the app`() {
        showReadReminder()

        device.notifications.single().done.actionIntent.send()

        device.await("the notification to go away") { device.notifications.isEmpty() }
        device.await("the check-in") { checkIns.stored.value.isNotEmpty() }
        val checkIn = checkIns.stored.value.single()
        assertEquals(1L, checkIn.habitId)
        assertEquals(LocalDate.of(2026, 12, 4), checkIn.localDate)
        assertNull(shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity)
    }

    /** The alarm at midnight is inexact, so the button can be tapped before the app noticed. */
    @Test
    fun `Done of yesterday never checks in, even right after midnight`() {
        showReadReminder()
        val done = device.notifications.single().done.actionIntent

        clock.now = Instant.parse("2026-12-05T05:00:01Z")
        done.send()

        device.settle()
        assertEquals(emptyList<CheckIn>(), checkIns.stored.value)
    }

    /**
     * Android 12 and later block a receiver from opening an activity after a tap on a notification,
     * so the button itself has to hold an activity by then. Robolectric does not block it.
     */
    @Test
    fun `Done of yesterday opens the app`() {
        showReadReminder()

        device.fireAlarmsDueAt(Instant.parse("2026-12-05T05:30:00Z"))

        device.await("Done to open the app") {
            device.notifications.singleOrNull()?.done?.actionIntent?.isActivity == true
        }
        assertEquals(
            MainActivity::class.java.name,
            shadowOf(device.notifications.single().done.actionIntent).savedIntent.component?.className,
        )
        assertEquals(emptyList<CheckIn>(), checkIns.stored.value)
    }

    /** Read is the only reminder of the day, so no later one makes up for what this one missed. */
    @Test
    @Config(shadows = [LaggingNotificationManager::class])
    fun `Done of yesterday opens the app also when Android was slow to post the reminder`() {
        val manager = RuntimeEnvironment.getApplication()
            .getSystemService(NotificationManager::class.java)
        showReadReminder()
        (shadowOf(manager) as LaggingNotificationManager).caughtUp = true

        device.fireAlarmsDueAt(Instant.parse("2026-12-05T05:30:00Z"))

        device.await("Done to open the app") {
            device.notifications.singleOrNull()?.done?.actionIntent?.isActivity == true
        }
    }

    @Test
    fun `the app asks for notifications but never for exact alarms`() {
        val app = RuntimeEnvironment.getApplication()

        val permissions = app.packageManager
            .getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().toList()

        assertTrue(Manifest.permission.POST_NOTIFICATIONS in permissions)
        assertFalse(Manifest.permission.SCHEDULE_EXACT_ALARM in permissions)
        assertFalse(Manifest.permission.USE_EXACT_ALARM in permissions)
    }

    private fun scheduleRead() {
        habits.stored.value = listOf(read)
        device.broadcast(Intent.ACTION_BOOT_COMPLETED)
        awaitAlarm("2026-12-04T13:00:00Z")
    }

    private fun showReadReminder() {
        scheduleRead()
        device.fireAlarmsDueAt(Instant.parse("2026-12-04T13:00:00Z"))
        device.await("the reminder of Read") { device.notifications.isNotEmpty() }
        device.settle()
    }

    private fun awaitAlarm(at: String) =
        device.await("an alarm at $at") { Instant.parse(at) in device.alarmTimes }

    private val read = habit(id = 1, name = "Read", at = LocalTime.of(8, 0))

    private fun habit(id: Long, name: String, at: LocalTime?) = Habit(
        id = id,
        name = name,
        emoji = "📖",
        colorIndex = 4,
        timeOfDay = TimeOfDay.MORNING,
        reminderTime = at,
        sortOrder = id.toInt(),
        createdDate = LocalDate.of(2026, 11, 20),
    )

    private fun checkIn(date: LocalDate) = CheckIn(
        habitId = 1,
        localDate = date,
        zoneId = "America/New_York",
        instant = date.atTime(LocalTime.NOON).atZone(ZoneId.of("America/New_York")).toInstant(),
    )
}
