package com.hdt.habittracker.domain

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/** Cases 21 to 28 of section 4 in docs/SPEC-MONETIZATION.md. All dates are in December. */
class FreezeGrantStreakTest {

    @Test
    fun `21 a grant on the last active day is kept`() =
        assertStreak(days = 1..3, grant = 3, today = 3, streak = 3, freezes = 2)

    @Test
    fun `22 a grant covers a second missed day`() =
        assertStreak(days = 1..3, grant = 3, today = 6, streak = 3, freezes = 0)

    @Test
    fun `23 a grant after the streak was lost saves nothing`() =
        assertStreak(days = 1..3, grant = 6, today = 6, streak = 0, freezes = 2)

    @Test
    fun `24 a grant of today is added after the missed day`() =
        assertStreak(days = 1..3, grant = 5, today = 5, streak = 3, freezes = 1)

    @Test
    fun `25 a grant covers the day it was given on`() =
        assertStreak(days = 1..3, grant = 5, today = 6, streak = 3, freezes = 0)

    @Test
    fun `26 a grant never raises the total above two`() =
        assertStreak(days = 1..7, grant = 7, today = 7, streak = 7, freezes = 2)

    @Test
    fun `27 a gap too long takes no freeze`() =
        assertStreak(days = 1..3, grant = 3, today = 9, streak = 0, freezes = 2)

    @Test
    fun `28 a grant without any check-in`() =
        assertStreak(days = IntRange.EMPTY, grant = 1, today = 1, streak = 0, freezes = 2)

    @Test
    fun `two grants of the same day count once`() {
        // The missed 2 December takes the first freeze, so the total is far from the cap of 2.
        val date = LocalDate.of(2026, 12, 3)

        val result = StreakCalculator.calculate(
            checkIns = listOf(checkIn(1), checkIn(3)),
            now = date.atTime(12, 0).atZone(NEW_YORK).toInstant(),
            zone = NEW_YORK,
            freezeGrants = listOf(date, date),
        )

        assertEquals("streak", 2, result.current)
        assertEquals("freezes", 1, result.freezes)
    }

    private fun assertStreak(days: IntRange, grant: Int, today: Int, streak: Int, freezes: Int) {
        val result = StreakCalculator.calculate(
            checkIns = days.map(::checkIn),
            now = LocalDate.of(2026, 12, today).atTime(12, 0).atZone(NEW_YORK).toInstant(),
            zone = NEW_YORK,
            freezeGrants = listOf(LocalDate.of(2026, 12, grant)),
        )
        assertEquals("streak", streak, result.current)
        assertEquals("freezes", freezes, result.freezes)
    }

    private fun checkIn(day: Int): CheckIn {
        val at = LocalDate.of(2026, 12, day).atTime(9, 0)
        return CheckIn(
            habitId = 1,
            localDate = at.toLocalDate(),
            zoneId = NEW_YORK.id,
            instant = at.atZone(NEW_YORK).toInstant(),
        )
    }

    private companion object {
        val NEW_YORK: ZoneId = ZoneId.of("America/New_York")
    }
}
