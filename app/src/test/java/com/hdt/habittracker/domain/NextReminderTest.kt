package com.hdt.habittracker.domain

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class NextReminderTest {

    private val newYork = ZoneId.of("America/New_York")
    private val eight = LocalTime.of(8, 0)

    @Test
    fun `is today while the time is still to come`() =
        assertNext("2026-12-04T13:00:00Z", eight, now = "2026-12-04T12:59:59Z")

    @Test
    fun `is tomorrow at the exact time, so a reminder never repeats itself`() =
        assertNext("2026-12-05T13:00:00Z", eight, now = "2026-12-04T13:00:00Z")

    @Test
    fun `keeps the local time when daylight saving starts`() =
        assertNext("2027-03-14T12:00:00Z", eight, now = "2027-03-13T13:00:00Z")

    /** 2:30 AM does not exist on March 14, 2027. */
    @Test
    fun `a time skipped by daylight saving moves an hour later`() =
        assertNext("2027-03-14T07:30:00Z", LocalTime.of(2, 30), now = "2027-03-14T05:00:00Z")

    private fun assertNext(expected: String, time: LocalTime, now: String) =
        assertEquals(Instant.parse(expected), nextReminder(time, Instant.parse(now), newYork))
}
