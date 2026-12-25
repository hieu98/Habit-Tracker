package com.hdt.habittracker.domain

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** The first moment after [now] when the clocks in [zone] show [time]. */
fun nextReminder(time: LocalTime, now: Instant, zone: ZoneId): Instant {
    val today = now.atZone(zone).toLocalDate()
    val reminderToday = today.atTime(time).atZone(zone).toInstant()
    if (reminderToday > now) return reminderToday
    return today.plusDays(1).atTime(time).atZone(zone).toInstant()
}
