package com.hdt.habittracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.TimeOfDay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String,
    val emoji: String,
    val colorIndex: Int,
    val timeOfDay: TimeOfDay,
    val reminderTime: LocalTime?,
    val sortOrder: Int,
    val createdDate: LocalDate,
    val archivedAt: Instant?,
    val deletedAt: Instant?,
)

fun HabitEntity.toDomain() = Habit(
    id = id,
    name = name,
    emoji = emoji,
    colorIndex = colorIndex,
    timeOfDay = timeOfDay,
    reminderTime = reminderTime,
    sortOrder = sortOrder,
    createdDate = createdDate,
    archivedAt = archivedAt,
    deletedAt = deletedAt,
)

fun Habit.toEntity() = HabitEntity(
    id = id,
    name = name,
    emoji = emoji,
    colorIndex = colorIndex,
    timeOfDay = timeOfDay,
    reminderTime = reminderTime,
    sortOrder = sortOrder,
    createdDate = createdDate,
    archivedAt = archivedAt,
    deletedAt = deletedAt,
)
