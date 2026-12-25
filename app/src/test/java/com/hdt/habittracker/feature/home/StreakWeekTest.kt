package com.hdt.habittracker.feature.home

import com.hdt.habittracker.core.ui.DayState
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.CheckIn
import com.hdt.habittracker.domain.CoveredDay
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.Home
import com.hdt.habittracker.domain.ObserveHomeUseCase
import com.hdt.habittracker.domain.TimeOfDay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StreakWeekTest {

    private val sunday = LocalDate.of(2027, 1, 3)
    private val wednesday = sunday.plusDays(3)

    @Test
    fun `week runs from Sunday to Saturday`() {
        listOf(sunday, wednesday, sunday.plusDays(6)).forEach { today ->
            assertEquals(
                List(7) { sunday.plusDays(it.toLong()) },
                home(today).week().map { it.date },
            )
        }
    }

    @Test
    fun `tells all states apart`() {
        val home = home(
            today = sunday.plusDays(4),
            doneDays = setOf(sunday),
            coveredDays = mapOf(
                sunday.plusDays(1) to CoveredDay.FREEZE,
                sunday.plusDays(2) to CoveredDay.TRAVEL,
            ),
        )

        assertEquals(
            listOf(
                DayState.DONE,
                DayState.FREEZE,
                DayState.TRAVEL,
                DayState.MISSED,
                DayState.TODAY,
                DayState.FUTURE,
                DayState.FUTURE,
            ),
            home.week().map { it.state },
        )
    }

    @Test
    fun `today is done once checked in`() {
        val home = home(today = wednesday, doneDays = setOf(wednesday))

        assertEquals(DayState.DONE, home.week()[3].state)
    }

    // Case 13 of the spec: checked in on Thursday in Tokyo, then back in Los Angeles on Wednesday.
    @Test
    fun `flying west keeps the check-in of tomorrow and leaves today open`() {
        val home = home(
            today = wednesday,
            doneDays = setOf(wednesday.minusDays(1), wednesday.plusDays(1)),
            coveredDays = mapOf(wednesday to CoveredDay.FREEZE),
        )

        assertEquals(
            listOf(DayState.DONE, DayState.TODAY, DayState.DONE, DayState.FUTURE),
            home.week().map { it.state }.subList(2, 6),
        )
    }

    /** The only habit left is from Friday. The habit checked in on Monday has been deleted. */
    @Test
    fun `days before the first check-in are not missed but days after it are`() = runTest {
        val monday = sunday.plusDays(1)
        val friday = sunday.plusDays(5)

        val states = observedWeek(
            today = friday,
            habits = listOf(habit(createdDate = friday)),
            checkIns = listOf(
                CheckIn(
                    habitId = 9,
                    localDate = monday,
                    zoneId = zone.id,
                    instant = noon(monday),
                ),
            ),
        )

        assertNotEquals(DayState.MISSED, states[0])
        assertEquals(
            listOf(
                DayState.DONE,
                DayState.MISSED,
                DayState.MISSED,
                DayState.MISSED,
                DayState.TODAY,
                DayState.FUTURE,
            ),
            states.drop(1),
        )
    }

    @Test
    fun `an archived habit created earlier still marks the start`() = runTest {
        val monday = sunday.plusDays(1)
        val archived = habit(createdDate = monday).copy(id = 2, archivedAt = noon(wednesday))

        val states = observedWeek(
            today = wednesday,
            habits = listOf(habit(createdDate = wednesday), archived),
            checkIns = emptyList(),
        )

        assertNotEquals(DayState.MISSED, states[0])
        assertEquals(
            listOf(DayState.MISSED, DayState.MISSED, DayState.TODAY),
            states.subList(1, 4),
        )
    }

    private val zone = ZoneId.of("America/New_York")

    private fun noon(date: LocalDate) = date.atTime(LocalTime.NOON).atZone(zone).toInstant()

    private fun habit(createdDate: LocalDate) = Habit(
        id = 1,
        name = "Read",
        emoji = "📖",
        colorIndex = 4,
        timeOfDay = TimeOfDay.MORNING,
        sortOrder = 0,
        createdDate = createdDate,
    )

    private suspend fun observedWeek(
        today: LocalDate,
        habits: List<Habit>,
        checkIns: List<CheckIn>,
    ): List<DayState> {
        val clock = FakeClock(noon(today), zone)
        val habitRepository = FakeHabitRepository().apply { stored.value = habits }
        val checkInRepository = FakeCheckInRepository(clock).apply { stored.value = checkIns }
        return ObserveHomeUseCase(habitRepository, checkInRepository, clock)(flowOf(today))
            .first()
            .week()
            .map { it.state }
    }

    private fun home(
        today: LocalDate,
        doneDays: Set<LocalDate> = emptySet(),
        coveredDays: Map<LocalDate, CoveredDay> = emptyMap(),
    ) = Home(date = today, groups = emptyList(), doneDays = doneDays, coveredDays = coveredDays)
}
