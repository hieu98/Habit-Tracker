package com.hdt.habittracker.feature.home

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.TimeOfDay
import com.hdt.habittracker.turnOffMonetization
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/** The real app with its real database. Adds its own habit and removes it afterwards. */
@RunWith(AndroidJUnit4::class)
class HomeCheckInDeviceTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val habits: HabitRepository by lazy { GlobalContext.get().get() }
    private val checkIns: CheckInRepository by lazy { GlobalContext.get().get() }
    private val name = "Device test habit"
    private var habitId = 0L

    @Before
    fun addHabit() = runBlocking {
        habitId = habits.add(
            Habit(
                name = name,
                emoji = "💧",
                colorIndex = 0,
                timeOfDay = TimeOfDay.MORNING,
                sortOrder = 0,
                createdDate = LocalDate.of(2026, 1, 1),
            ),
        )
    }

    @After
    fun removeHabit() = runBlocking {
        storedDates().forEach { checkIns.undoCheckIn(habitId, it) }
        habits.delete(habitId)
    }

    @Test
    fun checkButton_storesOneCheckIn_andSecondTapRemovesIt() {
        val button = hasContentDescription(name)
        waitForNode { compose.onAllNodesWithText("Morning").fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(button)
        compose.onNode(button).assertIsOff().performClick()

        waitForNode { compose.onAllNodes(button and isOn()).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, runBlocking { storedDates() }.size)

        compose.onNode(button).performClick()

        waitForNode { compose.onAllNodes(button and isOff()).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(emptyList<LocalDate>(), runBlocking { storedDates() })
    }

    private fun waitForNode(condition: () -> Boolean) =
        compose.waitUntil(timeoutMillis = 5_000, condition = condition)

    private suspend fun storedDates(): List<LocalDate> =
        checkIns.observeCheckIns().first().filter { it.habitId == habitId }.map { it.localDate }

    companion object {
        /** The activity opens on Home only when the onboarding is done. */
        @BeforeClass
        @JvmStatic
        fun finishOnboarding() = runBlocking {
            turnOffMonetization()
            GlobalContext.get().get<OnboardingRepository>().setDone()
        }
    }
}
