package com.hdt.habittracker.domain

import com.hdt.habittracker.data.FakeClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CheckInUseCaseTest {

    private val clock = FakeClock(Instant.parse("2026-12-03T17:00:00Z"), ZoneId.of("America/New_York"))
    private val habits = FakeHabitRepository()
    private val checkIns = FakeCheckInRepository(clock)
    private val notices = FakeHomeNoticeRepository()
    private val analytics = FakeAnalytics()
    private val checkIn = createCheckIn()

    @Test
    fun `logs where it came from, the streak and whether it is the first of the day`() = runTest {
        habits.stored.value = listOf(habit(1), habit(2), habit(3))
        checkIn(1, CheckInFrom.HOME)
        clock.now = Instant.parse("2026-12-04T17:00:00Z")
        checkIn(1, CheckInFrom.NOTIFICATION)
        checkIn(2, CheckInFrom.HOME)

        assertEquals(
            listOf(
                AnalyticsEvent.CheckedIn(CheckInFrom.HOME, streak = 1, isFirstToday = true),
                AnalyticsEvent.CheckedIn(CheckInFrom.NOTIFICATION, streak = 2, isFirstToday = true),
                AnalyticsEvent.CheckedIn(CheckInFrom.HOME, streak = 2, isFirstToday = false),
            ),
            analytics.events.toList(),
        )
    }

    @Test
    fun `a double tap logs one check-in`() = runTest {
        habits.stored.value = listOf(habit(1), habit(2))

        repeat(2) { launch { checkIn(1, CheckInFrom.HOME) } }
        testScheduler.advanceUntilIdle()

        assertEquals(1, analytics.named("check_in").size)
    }

    @Test
    fun `all done is logged once a day, also after undo and a restart`() = runTest {
        habits.stored.value = listOf(habit(1), habit(2))
        checkIn(1, CheckInFrom.HOME)
        assertEquals(0, analytics.named("all_done").size)

        // The last one can also come from a notification, with Home closed.
        checkIn(2, CheckInFrom.NOTIFICATION)
        val allDone = AnalyticsEvent.AllDone(habitCount = 2, streak = 1)
        assertEquals(listOf(allDone), analytics.named("all_done"))

        checkIns.undoCheckIn(2, LocalDate.of(2026, 12, 3))
        createCheckIn()(2, CheckInFrom.HOME)
        assertEquals(listOf(allDone), analytics.named("all_done"))

        clock.now = Instant.parse("2026-12-04T17:00:00Z")
        listOf(1L, 2L).forEach { checkIn(it, CheckInFrom.HOME) }
        assertEquals(listOf(allDone, allDone.copy(streak = 2)), analytics.named("all_done"))
    }

    /** With the same stored days, but nothing kept in memory. */
    private fun createCheckIn() =
        CheckInUseCase(checkIns, ObserveHomeUseCase(habits, checkIns, clock), notices, analytics)

    private fun habit(id: Long) = Habit(
        id = id,
        name = "Habit $id",
        emoji = "💧",
        colorIndex = 0,
        timeOfDay = TimeOfDay.MORNING,
        sortOrder = id.toInt(),
        createdDate = LocalDate.of(2026, 12, 1),
    )
}
