package com.hdt.habittracker.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@Database(entities = [HabitEntity::class, CheckInEntity::class], version = 1)
@TypeConverters(TimeConverters::class)
abstract class HabitDatabase : RoomDatabase() {

    abstract fun habitDao(): HabitDao

    abstract fun checkInDao(): CheckInDao
}

/** ISO-8601 text keeps full precision, and a stored date has no zone to be shifted by. */
class TimeConverters {

    @TypeConverter
    fun dateToText(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun textToDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter
    fun timeToText(value: LocalTime?): String? = value?.toString()

    @TypeConverter
    fun textToTime(value: String?): LocalTime? = value?.let(LocalTime::parse)

    @TypeConverter
    fun instantToText(value: Instant?): String? = value?.toString()

    @TypeConverter
    fun textToInstant(value: String?): Instant? = value?.let(Instant::parse)
}
