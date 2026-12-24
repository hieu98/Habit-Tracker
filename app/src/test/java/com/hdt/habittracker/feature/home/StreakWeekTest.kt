package com.hdt.habittracker.feature.home

import com.hdt.habittracker.core.ui.DayState
import com.hdt.habittracker.domain.CoveredDay
import com.hdt.habittracker.domain.Home
import java.time.LocalDate
import org.junit.Assert.assertEquals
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

    private fun home(
        today: LocalDate,
        doneDays: Set<LocalDate> = emptySet(),
        coveredDays: Map<LocalDate, CoveredDay> = emptyMap(),
    ) = Home(date = today, groups = emptyList(), doneDays = doneDays, coveredDays = coveredDays)
}
