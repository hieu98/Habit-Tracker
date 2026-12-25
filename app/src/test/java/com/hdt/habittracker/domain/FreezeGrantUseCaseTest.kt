package com.hdt.habittracker.domain

import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Case 22 of section 4 in docs/SPEC-MONETIZATION.md, seen through the screens: done on Dec 1 to 3,
 * a freeze given on Dec 3, looked at on Dec 6. Without the grant the streak would be lost.
 */
class FreezeGrantUseCaseTest {

    private val zone = ZoneId.of("America/New_York")
    private val today = LocalDate.of(2026, 12, 6)
    private val clock = Clock.fixed(today.atTime(12, 0).atZone(zone).toInstant(), zone)
    private val habits = FakeHabitRepository().apply {
        stored.value = listOf(
            Habit(
                id = 1,
                name = "Read",
                emoji = "📖",
                colorIndex = 0,
                timeOfDay = TimeOfDay.EVENING,
                sortOrder = 0,
                createdDate = LocalDate.of(2026, 12, 1),
            ),
        )
    }
    private val checkIns = FakeCheckInRepository(clock).apply {
        stored.value = (1..3).map { day ->
            val date = LocalDate.of(2026, 12, day)
            CheckIn(
                habitId = 1,
                localDate = date,
                zoneId = zone.id,
                instant = date.atTime(9, 0).atZone(zone).toInstant(),
            )
        }
        freezeDates.value = listOf(LocalDate.of(2026, 12, 3))
    }

    @Test
    fun `home keeps the streak that a given freeze saved`() = runTest {
        val home = ObserveHomeUseCase(habits, checkIns, clock)(flowOf(today)).first()

        assertEquals(3, home.streak)
        assertEquals(0, home.freezes)
        assertEquals(3, home.groups.single().habits.single().streak)
    }

    @Test
    fun `habit detail keeps the streak that a given freeze saved`() = runTest {
        val detail = ObserveHabitDetailUseCase(habits, checkIns, clock)(1, flowOf(today)).first()

        assertEquals(3, detail.streak)
    }
}
