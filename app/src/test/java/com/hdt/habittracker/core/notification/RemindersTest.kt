package com.hdt.habittracker.core.notification

import android.app.Application
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.CheckIn
import com.hdt.habittracker.domain.CheckInFrom
import com.hdt.habittracker.domain.CheckInUseCase
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.ObserveHomeUseCase
import com.hdt.habittracker.domain.TimeOfDay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** It is Friday, Dec 4, 2026, 7:00 AM in New York (12:00 UTC). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RemindersTest {

    private val clock = FakeClock(Instant.parse("2026-12-04T12:00:00Z"), ZoneId.of("America/New_York"))
    private val habits = FakeHabitRepository()
    private val checkIns = FakeCheckInRepository(clock)
    private val settings = FakeSettingsRepository()
    private val device = FakeDevice(clock)
    private val analytics = FakeAnalytics()
    private val checkIn = CheckInUseCase(
        checkIns,
        ObserveHomeUseCase(habits, checkIns, clock),
        FakeHomeNoticeRepository(),
        analytics,
    )
    private val reminders = Reminders(
        RuntimeEnvironment.getApplication(),
        habits,
        checkIns,
        settings,
        clock,
        checkIn,
        analytics,
    )

    private val today = LocalDate.of(2026, 12, 4)
    private val dueAt = Instant.parse("2026-12-04T13:00:00Z")

    @Before
    fun setUp() {
        setNotificationsAllowed(true)
        habits.stored.value = listOf(habit(id = 1, name = "Read"))
    }

    /** Android may deliver the alarm some minutes late. Until then nothing may move it. */
    @Test
    fun `an alarm that is due stays when the app opens and another habit changes`() =
        runTest(UnconfinedTestDispatcher()) {
            reminders.onBoot()
            clock.now = dueAt.plusSeconds(180)

            backgroundScope.launch { reminders.watch() }
            habits.add(habit(id = 0, name = "Walk"))
            reminders.onBoot()

            assertEquals(
                listOf(dueAt, Instant.parse("2026-12-05T13:00:00Z")),
                device.alarmTimes.sorted(),
            )
        }

    @Test
    fun `a reminder that a force stop swallowed comes when the app opens later that day`() =
        runTest(UnconfinedTestDispatcher()) {
            reminders.onBoot()
            device.dropAlarms()
            clock.now = dueAt.plusSeconds(3600)

            backgroundScope.launch { reminders.watch() }

            assertEquals(listOf(dueAt), device.alarmTimes)
        }

    @Test
    fun `opening the app after the reminder of today does not remind again`() =
        runTest(UnconfinedTestDispatcher()) {
            reminders.onBoot()
            clock.now = dueAt
            reminders.remind(habitId = 1, date = today)
            device.dropAlarms()

            backgroundScope.launch { reminders.watch() }

            assertEquals(listOf(Instant.parse("2026-12-05T13:00:00Z")), device.alarmTimes)
        }

    @Test
    fun `an alarm that arrives after midnight does not remind of the new day`() = runTest {
        clock.now = Instant.parse("2026-12-05T05:05:00Z")

        reminders.remind(habitId = 1, date = today)

        assertEquals(emptyList<String>(), device.notifications.map { it.title })
    }

    @Test
    fun `archiving a habit cancels its alarm and removes its notification`() =
        runTest(UnconfinedTestDispatcher()) {
            backgroundScope.launch { reminders.watch() }
            clock.now = dueAt
            reminders.remind(habitId = 1, date = today)
            assertEquals(listOf("Read"), device.notifications.map { it.title })

            habits.archive(1)

            assertEquals(emptyList<String>(), device.notifications.map { it.title })
            // What is left is the alarm at midnight for the Done buttons.
            assertEquals(listOf(Instant.parse("2026-12-05T05:00:00Z")), device.alarmTimes)
        }

    @Test
    fun `opening the app removes the notification of yesterday`() =
        runTest(UnconfinedTestDispatcher()) {
            clock.now = dueAt
            reminders.remind(habitId = 1, date = today)
            clock.now = Instant.parse("2026-12-05T12:00:00Z")

            backgroundScope.launch { reminders.watch() }

            assertEquals(emptyList<String>(), device.notifications.map { it.title })
        }

    @Test
    fun `turning all reminders off cancels alarms and notifications, turning them on sets them again`() =
        runTest(UnconfinedTestDispatcher()) {
            backgroundScope.launch { reminders.watch() }
            clock.now = dueAt
            reminders.remind(habitId = 1, date = today)

            settings.setRemindersOn(false)

            assertEquals(emptyList<String>(), device.notifications.map { it.title })
            // What is left is the alarm at midnight for the Done buttons.
            assertEquals(listOf(Instant.parse("2026-12-05T05:00:00Z")), device.alarmTimes)

            settings.setRemindersOn(true)

            assertEquals(
                listOf(Instant.parse("2026-12-05T05:00:00Z"), Instant.parse("2026-12-05T13:00:00Z")),
                device.alarmTimes.sorted(),
            )
        }

    @Test
    fun `with all reminders off nothing is scheduled or shown while the app is closed`() = runTest {
        settings.setRemindersOn(false)
        clock.now = dueAt

        reminders.onBoot()
        reminders.reschedule()
        reminders.remind(habitId = 1, date = today)

        assertEquals(emptyList<Instant>(), device.alarmTimes)
        assertEquals(emptyList<String>(), device.notifications.map { it.title })
    }

    @Test
    fun `logs the reminder and its Done button with the check-in from the notification`() = runTest {
        clock.now = dueAt
        reminders.remind(habitId = 1, date = today)
        reminders.done(habitId = 1, date = today)

        assertEquals(
            listOf(
                AnalyticsEvent.ReminderShown,
                AnalyticsEvent.CheckedIn(CheckInFrom.NOTIFICATION, streak = 1, isFirstToday = true),
                AnalyticsEvent.AllDone(habitCount = 1, streak = 1),
                AnalyticsEvent.ReminderDone,
            ),
            analytics.events.toList(),
        )
    }

    @Test
    fun `logs no reminder that Android blocks and no Done of yesterday`() = runTest {
        setNotificationsAllowed(false)
        clock.now = dueAt
        reminders.remind(habitId = 1, date = today)
        clock.now = Instant.parse("2026-12-05T12:00:00Z")
        reminders.done(habitId = 1, date = today)

        assertEquals(emptyList<AnalyticsEvent>(), analytics.events.toList())
    }

    /** Case 22 of section 4 in docs/SPEC-MONETIZATION.md: Dec 4 and 5 are both covered. */
    @Test
    fun `the reminder counts the streak that a given freeze saved`() = runTest {
        checkIns.stored.value = (1..3).map { day ->
            CheckIn(
                habitId = 1,
                localDate = LocalDate.of(2026, 12, day),
                zoneId = "America/New_York",
                instant = Instant.parse("2026-12-0${day}T14:00:00Z"),
            )
        }
        checkIns.freezeDates.value = listOf(LocalDate.of(2026, 12, 3))
        clock.now = Instant.parse("2026-12-06T13:00:00Z")

        reminders.remind(habitId = 1, date = LocalDate.of(2026, 12, 6))

        assertEquals(
            listOf("3 days so far. Keep it going."),
            device.notifications.map { it.text },
        )
    }

    private fun habit(id: Long, name: String) = Habit(
        id = id,
        name = name,
        emoji = "📖",
        colorIndex = 4,
        timeOfDay = TimeOfDay.MORNING,
        reminderTime = LocalTime.of(8, 0),
        sortOrder = 0,
        createdDate = LocalDate.of(2026, 12, 1),
    )
}
