package com.hdt.habittracker.core.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.core.theme.LightAppColors
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "vi-w360dp-h800dp")
class ComponentsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `each bead reads out its day and state in English`() {
        val monday = LocalDate.of(2026, 1, 5)
        val states = listOf(
            DayState.FREEZE,
            DayState.DONE,
            DayState.TRAVEL,
            DayState.DONE,
            DayState.MISSED,
            DayState.TODAY,
            DayState.FUTURE,
        )
        compose.setContent {
            HabitTrackerTheme {
                StreakThread(
                    days = states.mapIndexed { index, state ->
                        StreakDay(monday.plusDays(index.toLong()), state)
                    },
                    today = monday.plusDays(5),
                )
            }
        }

        listOf(
            "Monday, saved by a freeze",
            "Tuesday, done",
            "Wednesday, saved by travel",
            "Friday, missed",
            "Saturday, today, not done yet",
            "Sunday, coming up",
        ).forEach { compose.onNodeWithContentDescription(it).assertExists() }
    }

    @Test
    fun `link takes the color of the later bead when both days kept the streak`() {
        with(LightAppColors) {
            assertEquals(ice, link(DayState.DONE, DayState.FREEZE))
            assertEquals(brand, link(DayState.FREEZE, DayState.DONE))
            assertEquals(travel, link(DayState.DONE, DayState.TRAVEL))
            assertEquals(surface2, link(DayState.DONE, DayState.TODAY))
            assertEquals(surface2, link(DayState.MISSED, DayState.DONE))
        }
    }

    @Test
    fun `check button toggles both ways`() {
        var checked by mutableStateOf(false)
        compose.setContent {
            HabitTrackerTheme {
                CheckButton(checked, onCheckedChange = { checked = it }, habitName = "Read")
            }
        }
        val button = compose.onNodeWithContentDescription("Read")

        button.assertIsOff().performClick()
        button.assertIsOn().performClick()
        button.assertIsOff()
    }
}
