package com.hdt.habittracker.data

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.TimeOfDay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RoomRepositoriesTest {

    // 23:00 on Dec 23 in Los Angeles, already Dec 24 in UTC and Tokyo.
    private val clock = FakeClock(Instant.parse("2026-12-24T07:00:00Z"), LOS_ANGELES)

    private lateinit var database: HabitDatabase
    private lateinit var habits: HabitRepository
    private lateinit var checkIns: CheckInRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            HabitDatabase::class.java,
        ).allowMainThreadQueries().build()
        habits = RoomHabitRepository(database.habitDao(), clock)
        checkIns = RoomCheckInRepository(database.checkInDao(), clock)
    }

    @After
    fun tearDown() {
        database.close()
    }

    // Check-ins

    @Test
    fun `new database has no habits and no check-ins`() = runTest {
        assertEquals(emptyList<Any>(), habits.observeHabits().first())
        assertEquals(emptyList<Any>(), checkIns.observeCheckIns().first())
    }

    @Test
    fun `stored check-in keeps its local date after the device moves to another zone`() = runTest {
        val habitId = habits.add(habit())
        checkIns.checkIn(habitId)

        clock.zoneId = TOKYO
        clock.now = Instant.parse("2026-12-24T19:00:00Z")

        val stored = checkIns.observeCheckIns().first().single()
        assertEquals(habitId, stored.habitId)
        assertEquals(LocalDate.of(2026, 12, 23), stored.localDate)
        assertEquals("America/Los_Angeles", stored.zoneId)
        assertEquals(Instant.parse("2026-12-24T07:00:00Z"), stored.instant)
    }

    @Test
    fun `checking in twice on one day keeps only the first check-in`() = runTest {
        val habitId = habits.add(habit())
        checkIns.checkIn(habitId)
        clock.now = Instant.parse("2026-12-24T07:00:01Z")
        checkIns.checkIn(habitId)

        val stored = checkIns.observeCheckIns().first().single()
        assertEquals(Instant.parse("2026-12-24T07:00:00Z"), stored.instant)
    }

    @Test
    fun `many simultaneous taps store one check-in`() = runTest {
        val habitId = habits.add(habit())

        withContext(Dispatchers.Default) {
            repeat(20) { launch { checkIns.checkIn(habitId) } }
        }

        assertEquals(1, checkIns.observeCheckIns().first().size)
    }

    @Test
    fun `database rejects a second row with the same habit and local date`() = runTest {
        checkIns.checkIn(habits.add(habit()))

        assertThrows(SQLiteConstraintException::class.java) {
            database.openHelper.writableDatabase.execSQL(
                "INSERT INTO check_ins (habitId, localDate, zoneId, instant) " +
                    "SELECT habitId, localDate, zoneId, instant FROM check_ins",
            )
        }
    }

    @Test
    fun `same local date in a new zone is still one check-in`() = runTest {
        val habitId = habits.add(habit())
        // 08:00 on Dec 24 in Tokyo, then 12:00 on Dec 24 in Los Angeles.
        clock.zoneId = TOKYO
        clock.now = Instant.parse("2026-12-23T23:00:00Z")
        checkIns.checkIn(habitId)
        clock.zoneId = LOS_ANGELES
        clock.now = Instant.parse("2026-12-24T20:00:00Z")
        checkIns.checkIn(habitId)

        val stored = checkIns.observeCheckIns().first().single()
        assertEquals(LocalDate.of(2026, 12, 24), stored.localDate)
        assertEquals("Asia/Tokyo", stored.zoneId)
    }

    @Test
    fun `check-ins just before and just after midnight are two days`() = runTest {
        val habitId = habits.add(habit())
        clock.now = Instant.parse("2026-12-24T07:59:00Z")
        checkIns.checkIn(habitId)
        clock.now = Instant.parse("2026-12-24T08:01:00Z")
        checkIns.checkIn(habitId)

        assertEquals(
            setOf(LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 24)),
            checkIns.observeCheckIns().first().map { it.localDate }.toSet(),
        )
    }

    @Test
    fun `undo removes the row from the database`() = runTest {
        val habitId = habits.add(habit())
        checkIns.checkIn(habitId)

        checkIns.undoCheckIn(habitId, LocalDate.of(2026, 12, 23))

        assertEquals(0, count("SELECT COUNT(*) FROM check_ins"))
    }

    @Test
    fun `undo leaves other days and other habits alone`() = runTest {
        val first = habits.add(habit())
        val second = habits.add(habit())
        checkIns.checkIn(first)
        checkIns.checkIn(second)
        clock.now = Instant.parse("2026-12-25T07:00:00Z")
        checkIns.checkIn(first)

        checkIns.undoCheckIn(first, LocalDate.of(2026, 12, 23))

        assertEquals(
            setOf(second to LocalDate.of(2026, 12, 23), first to LocalDate.of(2026, 12, 24)),
            checkIns.observeCheckIns().first().map { it.habitId to it.localDate }.toSet(),
        )
    }

    @Test
    fun `checking in again after undo stores the day again`() = runTest {
        val habitId = habits.add(habit())
        checkIns.checkIn(habitId)
        checkIns.undoCheckIn(habitId, LocalDate.of(2026, 12, 23))

        checkIns.checkIn(habitId)

        assertEquals(
            listOf(LocalDate.of(2026, 12, 23)),
            checkIns.observeCheckIns().first().map { it.localDate },
        )
    }

    // Habits

    @Test
    fun `stored habit is read back with every field unchanged`() = runTest {
        val habit = Habit(
            name = "Read 2 pages",
            emoji = "📖",
            colorIndex = 7,
            timeOfDay = TimeOfDay.EVENING,
            reminderTime = LocalTime.of(20, 30),
            sortOrder = 3,
            createdDate = LocalDate.of(2026, 12, 1),
            archivedAt = Instant.parse("2026-12-20T10:15:30Z"),
        )

        val id = habits.add(habit)

        assertEquals(listOf(habit.copy(id = id)), habits.observeHabits().first())
    }

    @Test
    fun `habits are listed by sort order`() = runTest {
        habits.add(habit(name = "Third", sortOrder = 2))
        habits.add(habit(name = "First", sortOrder = 0))
        habits.add(habit(name = "Second", sortOrder = 1))

        assertEquals(
            listOf("First", "Second", "Third"),
            habits.observeHabits().first().map { it.name },
        )
    }

    @Test
    fun `updating a habit saves the change and keeps its check-ins`() = runTest {
        val id = habits.add(habit(name = "Walk"))
        checkIns.checkIn(id)

        habits.update(habit(name = "Long walk").copy(id = id))

        assertEquals(listOf("Long walk"), habits.observeHabits().first().map { it.name })
        assertEquals(listOf(id), checkIns.observeCheckIns().first().map { it.habitId })
    }

    @Test
    fun `deleting a habit hides only that habit and keeps its check-ins`() = runTest {
        val deleted = habits.add(habit())
        val kept = habits.add(habit())
        checkIns.checkIn(deleted)

        habits.delete(deleted)

        assertEquals(listOf(kept), habits.observeHabits().first().map { it.id })
        assertEquals(listOf(deleted), checkIns.observeCheckIns().first().map { it.habitId })
    }

    @Test
    fun `deleted habit stays in the database marked as deleted`() = runTest {
        val id = habits.add(habit())

        habits.delete(id)

        assertEquals(
            1,
            count("SELECT COUNT(*) FROM habits WHERE id = $id AND deletedAt IS NOT NULL"),
        )
    }

    private fun habit(name: String = "Stretch for 2 minutes", sortOrder: Int = 0) = Habit(
        name = name,
        emoji = "🧘",
        colorIndex = 0,
        timeOfDay = TimeOfDay.MORNING,
        sortOrder = sortOrder,
        createdDate = LocalDate.of(2026, 12, 23),
    )

    private fun count(sql: String): Int =
        database.openHelper.writableDatabase.query(sql).use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private companion object {
        val LOS_ANGELES: ZoneId = ZoneId.of("America/Los_Angeles")
        val TOKYO: ZoneId = ZoneId.of("Asia/Tokyo")
    }
}
