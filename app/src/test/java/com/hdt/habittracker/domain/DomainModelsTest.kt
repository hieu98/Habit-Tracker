package com.hdt.habittracker.domain

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class DomainModelsTest {

    @Test
    fun `check-in keeps the date, zone and instant it was created with`() {
        val instant = Instant.parse("2026-12-24T07:00:00Z")

        // 23:00 on Dec 23 in Los Angeles, already Dec 24 in UTC and Tokyo.
        val checkIn = CheckIn(
            habitId = 1,
            localDate = LocalDate.of(2026, 12, 23),
            zoneId = "America/Los_Angeles",
            instant = instant,
        )

        assertEquals(LocalDate.of(2026, 12, 23), checkIn.localDate)
        assertEquals("America/Los_Angeles", checkIn.zoneId)
        assertEquals(instant, checkIn.instant)
    }

    @Test
    fun `times of day are declared in the order Home shows them`() {
        assertEquals(
            listOf(TimeOfDay.MORNING, TimeOfDay.AFTERNOON, TimeOfDay.EVENING, TimeOfDay.ANYTIME),
            TimeOfDay.entries.toList(),
        )
    }
}
