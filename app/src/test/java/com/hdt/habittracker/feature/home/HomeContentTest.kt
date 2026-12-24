package com.hdt.habittracker.feature.home

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.Home
import com.hdt.habittracker.domain.HomeGroup
import com.hdt.habittracker.domain.HomeHabit
import com.hdt.habittracker.domain.TimeOfDay
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "vi-w360dp-h800dp")
class HomeContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val haptics = mutableListOf<HapticFeedbackType>()

    @Test
    fun `shows the date, the progress and only the groups with habits`() {
        show(inProgress)

        compose.onNodeWithText("Wed, Jan 6").assertExists()
        compose.onNodeWithText("1 of 2 done").assertExists()
        compose.onNodeWithText("Morning").assertExists()
        compose.onNodeWithText("Evening").assertExists()
        compose.onNodeWithText("Afternoon").assertDoesNotExist()
        compose.onNodeWithText("Anytime").assertDoesNotExist()
        compose.onNodeWithText("12-day streak").assertExists()
    }

    @Test
    fun `check button checks in with a vibration and does not open the habit`() {
        show(inProgress)

        compose.onNodeWithContentDescription("Read").performClick()

        compose.runOnIdle {
            assertEquals(listOf("check 2 true"), calls)
            assertEquals(listOf(HapticFeedbackType.Confirm), haptics)
        }
    }

    @Test
    fun `check button of a done habit undoes it and does not open the habit`() {
        show(inProgress)

        compose.onNodeWithContentDescription("Drink water").assertIsOn().performClick()

        compose.runOnIdle { assertEquals(listOf("check 1 false"), calls) }
    }

    @Test
    fun `row, add button and gear report where to go`() {
        show(inProgress)

        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithContentDescription("Add a habit").performClick()
        compose.onNodeWithContentDescription("Settings").performClick()

        compose.runOnIdle { assertEquals(listOf("open 2", "add", "settings"), calls) }
    }

    @Test
    fun `empty home offers two ways to add a habit`() {
        show(Home(date = LocalDate.of(2027, 1, 6), groups = emptyList()))

        compose.onNodeWithText("What's one thing you'd do daily?").assertExists()
        compose.onNodeWithText("Add your first habit").performScrollTo().performClick()
        compose.onNodeWithText("Browse ideas").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Add a habit").assertDoesNotExist()

        compose.runOnIdle { assertEquals(listOf("add", "add"), calls) }
    }

    private fun show(home: Home) = compose.setContent {
        val feedback = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                haptics += hapticFeedbackType
            }
        }
        CompositionLocalProvider(LocalHapticFeedback provides feedback) {
            HabitTrackerTheme {
                HomeContent(
                    uiState = HomeUiState.Content(home),
                    onCheckedChange = { id, checked -> calls += "check $id $checked" },
                    onAddHabit = { calls += "add" },
                    onOpenHabit = { calls += "open $it" },
                    onOpenSettings = { calls += "settings" },
                )
            }
        }
    }

    private val inProgress = Home(
        date = LocalDate.of(2027, 1, 6),
        groups = listOf(
            HomeGroup(
                TimeOfDay.MORNING,
                listOf(HomeHabit(habit(1, "Drink water"), streak = 12, isDone = true)),
            ),
            HomeGroup(
                TimeOfDay.EVENING,
                listOf(HomeHabit(habit(2, "Read"), streak = 0, isDone = false)),
            ),
        ),
    )

    private fun habit(id: Long, name: String) = Habit(
        id = id,
        name = name,
        emoji = "💧",
        colorIndex = 0,
        timeOfDay = TimeOfDay.MORNING,
        sortOrder = 0,
        createdDate = LocalDate.of(2027, 1, 1),
    )
}
