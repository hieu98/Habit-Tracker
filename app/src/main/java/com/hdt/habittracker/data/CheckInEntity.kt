package com.hdt.habittracker.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.hdt.habittracker.domain.CheckIn
import java.time.Instant
import java.time.LocalDate

@Entity(
    tableName = "check_ins",
    indices = [Index(value = ["habitId", "localDate"], unique = true)],
)
data class CheckInEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val localDate: LocalDate,
    val zoneId: String,
    val instant: Instant,
)

fun CheckInEntity.toDomain() = CheckIn(
    id = id,
    habitId = habitId,
    localDate = localDate,
    zoneId = zoneId,
    instant = instant,
)
