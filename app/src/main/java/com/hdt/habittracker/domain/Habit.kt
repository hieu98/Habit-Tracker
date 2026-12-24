package com.hdt.habittracker.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** [id] is 0 until the habit is stored. */
data class Habit(
    val id: Long = 0,
    val name: String,
    val emoji: String,
    val colorIndex: Int,
    val timeOfDay: TimeOfDay,
    val reminderTime: LocalTime? = null,
    val sortOrder: Int,
    val createdDate: LocalDate,
    val archivedAt: Instant? = null,
    val deletedAt: Instant? = null,
)
