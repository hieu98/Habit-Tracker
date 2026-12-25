package com.hdt.habittracker.data

import android.app.Application
import androidx.room.Room
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.Home
import com.hdt.habittracker.domain.ObserveHomeUseCase
import com.hdt.habittracker.domain.TimeOfDay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Archive, restore and delete on a real database, seen from Home. "Read" was done on Dec 17 to 22
 * and "Walk" on Dec 23, which is today: a streak of 7 that rests almost only on "Read".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ArchiveAndDeleteTest {

    private val clock = FakeClock(noon(17), ZoneId.of("America/Los_Angeles"))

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
    fun tearDown() = database.close()

    @Test
    fun `archiving hides the habit from home and keeps the overall streak`() = runTest {
        val read = addReadAndWalk()
        assertStreak(home())

        habits.archive(read)

        assertEquals(listOf("Walk"), home().habitNames)
        assertStreak(home())
    }

    @Test
    fun `deleting hides the habit from home and keeps the overall streak`() = runTest {
        val read = addReadAndWalk()

        habits.delete(read)

        assertEquals(listOf("Walk"), home().habitNames)
        assertStreak(home())
    }

    @Test
    fun `deleting every habit keeps the overall streak`() = runTest {
        addReadAndWalk()

        habits.observeHabits().first().forEach { habits.delete(it.id) }

        assertEquals(emptyList<String>(), home().habitNames)
        assertStreak(home())
    }

    @Test
    fun `an archived habit is still stored with the moment it was archived`() = runTest {
        val read = addReadAndWalk()

        habits.archive(read)

        assertEquals(
            listOf(null, Instant.parse("2026-12-23T20:00:00Z")),
            habits.observeHabits().first().sortedByDescending { it.id }.map { it.archivedAt },
        )
    }

    @Test
    fun `restoring brings the habit back unchanged with its own streak`() = runTest {
        val read = addReadAndWalk()
        val before = home()
        habits.archive(read)

        habits.restore(read)

        assertEquals(before, home())
        assertEquals(6, home().groups.flatMap { it.habits }.first { it.habit.id == read }.streak)
    }

    /** Returns the id of "Read". */
    private suspend fun addReadAndWalk(): Long {
        val read = habits.add(habit("Read", sortOrder = 0))
        val walk = habits.add(habit("Walk", sortOrder = 1))
        for (day in 17..22) {
            clock.now = noon(day)
            checkIns.checkIn(read)
        }
        clock.now = noon(23)
        checkIns.checkIn(walk)
        return read
    }

    private suspend fun home(): Home =
        ObserveHomeUseCase(habits, checkIns, clock)(flowOf(LocalDate.of(2026, 12, 23))).first()

    private fun assertStreak(home: Home) {
        assertEquals(7, home.streak)
        assertEquals(2, home.freezes)
    }

    private val Home.habitNames: List<String>
        get() = groups.flatMap { it.habits }.map { it.habit.name }

    /** Noon in Los Angeles. */
    private fun noon(dayOfDecember: Int): Instant =
        Instant.parse("2026-12-${dayOfDecember}T20:00:00Z")

    private fun habit(name: String, sortOrder: Int) = Habit(
        name = name,
        emoji = "📖",
        colorIndex = 4,
        timeOfDay = TimeOfDay.EVENING,
        reminderTime = LocalTime.of(20, 30),
        sortOrder = sortOrder,
        createdDate = LocalDate.of(2026, 12, 17),
    )
}
