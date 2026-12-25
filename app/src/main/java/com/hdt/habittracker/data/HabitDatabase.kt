package com.hdt.habittracker.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@Database(
    entities = [HabitEntity::class, CheckInEntity::class, FreezeGrantEntity::class],
    version = 2,
)
@TypeConverters(TimeConverters::class)
abstract class HabitDatabase : RoomDatabase() {

    abstract fun habitDao(): HabitDao

    abstract fun checkInDao(): CheckInDao

    companion object {
        /** Adds the freeze grants. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `freeze_grants` " +
                        "(`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`date` TEXT NOT NULL, `source` TEXT NOT NULL)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_freeze_grants_date` " +
                        "ON `freeze_grants` (`date`)",
                )
            }
        }
    }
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
