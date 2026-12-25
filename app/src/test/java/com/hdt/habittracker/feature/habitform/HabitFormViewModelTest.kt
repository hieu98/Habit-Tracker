package com.hdt.habittracker.feature.habitform

import androidx.lifecycle.SavedStateHandle
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitNameError
import com.hdt.habittracker.domain.TimeOfDay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HabitFormViewModelTest {

    // Already December 4 in UTC: the created date has to follow the zone of the device.
    private val clock = FakeClock(Instant.parse("2026-12-04T02:00:00Z"), ZoneId.of("America/New_York"))
    private val habits = FakeHabitRepository()
    private val stored = Habit(
        id = 7,
        name = "Read",
        emoji = "📖",
        colorIndex = 4,
        timeOfDay = TimeOfDay.EVENING,
        reminderTime = LocalTime.of(21, 30),
        sortOrder = 3,
        createdDate = LocalDate.of(2026, 12, 1),
    )

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `stores a new habit with a trimmed name after the existing ones`() = runTest {
        habits.stored.value = listOf(stored)
        val viewModel = start(NEW_HABIT_ID)
        assertTrue(viewModel.content.isNew)

        viewModel.onNameChange("  Drink water ")
        viewModel.onEmojiChange("💧")
        viewModel.onColorChange(2)
        viewModel.onTimeOfDayChange(TimeOfDay.MORNING)
        viewModel.onReminderTimeChange(LocalTime.of(8, 0))
        viewModel.onSave()
        viewModel.saved.first()

        assertEquals(
            Habit(
                id = 8,
                name = "Drink water",
                emoji = "💧",
                colorIndex = 2,
                timeOfDay = TimeOfDay.MORNING,
                reminderTime = LocalTime.of(8, 0),
                sortOrder = 4,
                createdDate = LocalDate.of(2026, 12, 3),
            ),
            habits.stored.value.last(),
        )
    }

    @Test
    fun `tapping save twice stores one habit`() = runTest {
        val viewModel = start(NEW_HABIT_ID)
        viewModel.onNameChange("Read")

        repeat(2) { viewModel.onSave() }
        runCurrent()

        assertEquals(1, habits.stored.value.size)
    }

    @Test
    fun `a blank name is not saved and the error waits for the first save`() = runTest {
        val viewModel = start(NEW_HABIT_ID)
        viewModel.onNameChange("   ")
        assertNull(viewModel.content.nameError)

        viewModel.onSave()
        runCurrent()

        assertEquals(HabitNameError.EMPTY, viewModel.content.nameError)
        assertTrue(habits.stored.value.isEmpty())

        viewModel.onNameChange("Read")
        assertNull(viewModel.content.nameError)
    }

    @Test
    fun `a name that is too long shows its error at once and is not saved`() = runTest {
        val viewModel = start(NEW_HABIT_ID)

        viewModel.onNameChange("a".repeat(41))
        assertEquals(HabitNameError.TOO_LONG, viewModel.content.nameError)
        viewModel.onSave()
        runCurrent()

        assertTrue(habits.stored.value.isEmpty())
    }

    @Test
    fun `editing changes only the fields of the form`() = runTest {
        habits.stored.value = listOf(stored)
        val viewModel = start(stored.id)
        assertFalse(viewModel.content.isNew)
        assertEquals("Read", viewModel.content.form.name)

        viewModel.onNameChange("Read 2 pages")
        viewModel.onReminderTimeChange(null)
        viewModel.onSave()
        viewModel.saved.first()

        assertEquals(
            listOf(stored.copy(name = "Read 2 pages", reminderTime = null)),
            habits.stored.value,
        )
    }

    @Test
    fun `has changes only while the form differs from how it opened`() = runTest {
        habits.stored.value = listOf(stored)
        val viewModel = start(stored.id)
        assertFalse(viewModel.content.hasChanges)

        viewModel.onColorChange(1)
        assertTrue(viewModel.content.hasChanges)

        viewModel.onColorChange(4)
        assertFalse(viewModel.content.hasChanges)
    }

    @Test
    fun `unsaved input survives the process being killed`() = runTest {
        habits.stored.value = listOf(stored)
        val savedState = SavedStateHandle()
        start(stored.id, savedState).onNameChange("Read more")

        val restored = start(stored.id, savedState)

        assertEquals("Read more", restored.content.form.name)
        assertTrue(restored.content.hasChanges)
    }

    private fun TestScope.start(
        habitId: Long,
        savedState: SavedStateHandle = SavedStateHandle(),
    ): HabitFormViewModel {
        val viewModel =
            HabitFormViewModel(habitId, habits, clock, FakeSettingsRepository(), FakeAnalytics(), savedState)
        runCurrent()
        return viewModel
    }

    private val HabitFormViewModel.content: HabitFormUiState.Content
        get() = uiState.value as HabitFormUiState.Content
}
