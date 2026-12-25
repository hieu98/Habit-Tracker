package com.hdt.habittracker.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

@Entity(tableName = "freeze_grants", indices = [Index(value = ["date"], unique = true)])
data class FreezeGrantEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: LocalDate,
    /** `video` or `plus`. */
    val source: String,
)
