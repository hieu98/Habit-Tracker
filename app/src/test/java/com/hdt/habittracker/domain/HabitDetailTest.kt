package com.hdt.habittracker.domain

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HabitDetailTest {

    private val today = LocalDate.of(2027, 1, 31)

    @Test
    fun `a habit created today and not done yet has no rate`() {
        assertNull(rate(created = today))
    }

    @Test
    fun `a habit created and done today is at 100 percent`() {
        assertEquals(100, rate(created = today, today))
    }

    // 3 days before today, 2 of them done.
    @Test
    fun `today does not count until it is done`() {
        assertEquals(67, rate(created = daysAgo(3), daysAgo(3), daysAgo(1)))
        assertEquals(75, rate(created = daysAgo(3), daysAgo(3), daysAgo(1), today))
    }

    @Test
    fun `a habit that was never done is at 0 percent from the second day on`() {
        assertEquals(0, rate(created = daysAgo(1)))
    }

    @Test
    fun `an old habit is measured over 30 days`() {
        assertEquals(10, rate(created = daysAgo(200), daysAgo(1), daysAgo(2), daysAgo(3)))
    }

    // Without today the 30 days are 30 to 1 days ago, with today they are 29 to 0 days ago.
    @Test
    fun `the 30 days end yesterday until today is done`() {
        assertEquals(3, rate(created = daysAgo(200), daysAgo(30)))
        assertEquals(0, rate(created = daysAgo(200), daysAgo(31)))
        assertEquals(3, rate(created = daysAgo(200), daysAgo(30), today))
    }

    @Test
    fun `30 done days out of 30 are 100 percent`() {
        val done = (1L..40L).map { daysAgo(it) }.toTypedArray()

        assertEquals(100, rate(created = daysAgo(40), *done))
    }

    // Created and done in Tokyo, then back in Los Angeles where it is still the day before.
    @Test
    fun `after a flight west the last done day still counts`() {
        val tomorrow = today.plusDays(1)

        assertEquals(100, rate(created = tomorrow, tomorrow))
        assertNull(rate(created = tomorrow))
        assertEquals(100, rate(created = tomorrow, today, tomorrow))
    }

    @Test
    fun `the calendar runs from the month of creation to the current month`() {
        val detail = detail(created = LocalDate.of(2026, 11, 30))

        assertEquals(YearMonth.of(2026, 11), detail.firstMonth)
        assertEquals(YearMonth.of(2027, 1), detail.lastMonth)
    }

    @Test
    fun `the calendar has a month even when the habit was created in the next one`() {
        val detail = detail(created = LocalDate.of(2027, 2, 1))

        assertEquals(YearMonth.of(2027, 1), detail.firstMonth)
        assertEquals(YearMonth.of(2027, 1), detail.lastMonth)
    }

    // Habit 2 is done on Nov 26, so no freeze covers that day and habit 1 starts again on the 27th.
    @Test
    fun `use case takes the streaks from the check-ins of every habit`() = runTest {
        val zone = ZoneId.of("America/New_York")
        val now = LocalDate.of(2026, 12, 5).atTime(LocalTime.NOON).atZone(zone).toInstant()
        val clock = Clock.fixed(now, zone)
        val habits = FakeHabitRepository()
        val checkIns = FakeCheckInRepository(clock)
        habits.stored.value = listOf(habit(id = 1), habit(id = 2))
        checkIns.stored.value =
            listOf(23, 24, 25, 27, 28, 29).map { checkIn(habitId = 1, day = it, zone = zone) } +
            checkIn(habitId = 2, day = 26, zone = zone)

        val detail = ObserveHabitDetailUseCase(habits, checkIns, clock)
            .invoke(habitId = 1, today = flowOf(LocalDate.of(2026, 12, 5)))
            .first()

        assertEquals(3, detail.bestStreak)
        assertEquals(0, detail.streak)
        assertEquals(6, detail.doneDays.size)
        assertEquals(1L, detail.habit.id)
    }

    private fun checkIn(habitId: Long, day: Int, zone: ZoneId): CheckIn {
        val date = LocalDate.of(2026, 11, day)
        val instant: Instant = date.atTime(LocalTime.NOON).atZone(zone).toInstant()
        return CheckIn(habitId = habitId, localDate = date, zoneId = zone.id, instant = instant)
    }

    private fun daysAgo(days: Long): LocalDate = today.minusDays(days)

    private fun rate(created: LocalDate, vararg done: LocalDate): Int? =
        detail(created, *done).completionPercent

    private fun detail(created: LocalDate, vararg done: LocalDate) = HabitDetail(
        habit = habit(id = 1).copy(createdDate = created),
        today = today,
        streak = 0,
        bestStreak = 0,
        doneDays = done.toSet(),
    )

    private fun habit(id: Long) = Habit(
        id = id,
        name = "Read",
        emoji = "📖",
        colorIndex = 0,
        timeOfDay = TimeOfDay.EVENING,
        sortOrder = 0,
        createdDate = LocalDate.of(2026, 11, 1),
    )
}
