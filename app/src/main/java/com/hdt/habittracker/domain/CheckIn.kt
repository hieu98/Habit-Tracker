package com.hdt.habittracker.domain

import java.time.Instant
import java.time.LocalDate

/**
 * [id] is 0 until the check-in is stored.
 *
 * [localDate] is the user's day in [zoneId] at the moment of check-in. It is never recomputed,
 * so travelling to another time zone cannot move a past check-in to a different day.
 */
data class CheckIn(
    val id: Long = 0,
    val habitId: Long,
    val localDate: LocalDate,
    val zoneId: String,
    val instant: Instant,
)
