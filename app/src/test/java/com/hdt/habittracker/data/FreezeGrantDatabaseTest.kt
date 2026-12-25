package com.hdt.habittracker.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.hdt.habittracker.domain.FreezeSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FreezeGrantDatabaseTest {

    private val context = RuntimeEnvironment.getApplication()
    private val clock = FakeClock(Instant.parse("2026-12-24T07:00:00Z"), ZoneId.of("America/Los_Angeles"))
    private var database: HabitDatabase? = null

    @After
    fun tearDown() {
        database?.close()
    }

    private fun open(): HabitDatabase = Room
        .databaseBuilder(context, HabitDatabase::class.java, NAME)
        .addMigrations(HabitDatabase.MIGRATION_1_2)
        .allowMainThreadQueries()
        .build()
        .also { database = it }

    @Test
    fun `migration from version 1 keeps habits and check-ins`() = runTest {
        createVersion1()

        val database = open()

        assertEquals(listOf("Read"), database.habitDao().observeAll().first().map { it.name })
        assertEquals(
            listOf(LocalDate.of(2026, 12, 23)),
            database.checkInDao().observeAll().first().map { it.localDate },
        )
        assertEquals(emptyList<LocalDate>(), database.checkInDao().observeFreezeDates().first())
    }

    @Test
    fun `a second grant on the same day is ignored`() = runTest {
        val checkIns = RoomCheckInRepository(open().checkInDao(), clock)

        checkIns.addFreezeGrant(FreezeSource.VIDEO)
        checkIns.addFreezeGrant(FreezeSource.PLUS)

        // The local date of Los Angeles, not the UTC one.
        assertEquals(listOf(LocalDate.of(2026, 12, 23)), checkIns.observeFreezeDates().first())
    }

    /** The statements of schemas/1.json. */
    private fun createVersion1() {
        context.openOrCreateDatabase(NAME, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL(
                "CREATE TABLE `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, `emoji` TEXT NOT NULL, `colorIndex` INTEGER NOT NULL, " +
                    "`timeOfDay` TEXT NOT NULL, `reminderTime` TEXT, `sortOrder` INTEGER NOT NULL, " +
                    "`createdDate` TEXT NOT NULL, `archivedAt` TEXT, `deletedAt` TEXT)",
            )
            db.execSQL(
                "CREATE TABLE `check_ins` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`habitId` INTEGER NOT NULL, `localDate` TEXT NOT NULL, `zoneId` TEXT NOT NULL, " +
                    "`instant` TEXT NOT NULL)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX `index_check_ins_habitId_localDate` " +
                    "ON `check_ins` (`habitId`, `localDate`)",
            )
            db.execSQL(
                "INSERT INTO habits VALUES " +
                    "(1, 'Read', '📚', 0, 'MORNING', NULL, 0, '2026-12-01', NULL, NULL)",
            )
            db.execSQL(
                "INSERT INTO check_ins VALUES " +
                    "(1, 1, '2026-12-23', 'America/Los_Angeles', '2026-12-24T07:00:00Z')",
            )
            db.version = 1
        }
    }

    private companion object {
        const val NAME = "migration-test.db"
    }
}
