package com.hdt.habittracker.feature.home

import android.app.Application
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsEqualTo
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.domain.CoveredDay
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.Home
import com.hdt.habittracker.domain.HomeBanner
import com.hdt.habittracker.domain.HomeGroup
import com.hdt.habittracker.domain.HomeHabit
import com.hdt.habittracker.domain.TimeOfDay
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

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

    @Test
    fun `streak card shows the streak, the freezes and the week`() {
        show(
            inProgress.copy(
                streak = 15,
                freezes = 2,
                doneDays = setOf(LocalDate.of(2027, 1, 3), LocalDate.of(2027, 1, 5)),
                coveredDays = mapOf(LocalDate.of(2027, 1, 4) to CoveredDay.FREEZE),
            ),
        )

        compose.onNode(hasText("15") and hasText("day streak")).assertExists()
        compose.onNodeWithText("2 freezes").assertExists()
        compose.onNodeWithContentDescription("Sunday, done").assertExists()
        compose.onNodeWithContentDescription("Monday, saved by a freeze").assertExists()
        compose.onNodeWithContentDescription("Wednesday, today, not done yet").assertExists()
        compose.onNodeWithContentDescription("Saturday, coming up").assertExists()
    }

    // The device language here is Vietnamese, where plural resources would give "1 freezes".
    @Test
    fun `tapping the freezes explains them and back closes it`() {
        show(inProgress.copy(freezes = 1))

        compose.onNodeWithText("1 freeze").performClick()
        compose.onNodeWithText("Freezes save your streak").assertExists()

        @Suppress("DEPRECATION")
        compose.runOnUiThread { ShadowDialog.getLatestDialog().onBackPressed() }
        compose.onNodeWithText("Freezes save your streak").assertDoesNotExist()
        compose.runOnIdle { assertEquals(emptyList<String>(), calls) }
    }

    /** The chip is drawn 40 dp high, so 22 dp from its center is outside the shape but within 48. */
    @Test
    fun `a finger just above the freezes still opens the explanation`() {
        show(inProgress.copy(freezes = 1))
        val label = compose.onNodeWithText("1 freeze", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        compose.onRoot().performTouchInput {
            click(
                Offset(
                    x = ((label.left + label.right) / 2).toPx(),
                    y = ((label.top + label.bottom) / 2 - 22.dp).toPx(),
                ),
            )
        }

        compose.onNodeWithText("Freezes save your streak").assertExists()
    }

    /** The gear is drawn 2.3 dp inside its 24 dp icon, so the icon itself reaches 2 dp further. */
    @Test
    fun `gear lines up with the cards and keeps its touch target`() {
        show(inProgress)

        compose.onNodeWithContentDescription("Settings", useUnmergedTree = true)
            .getUnclippedBoundsInRoot().right.assertIsEqualTo(342.dp, "gear right edge")
        compose.onNodeWithContentDescription("Settings")
            .assertWidthIsEqualTo(48.dp)
            .assertHeightIsEqualTo(48.dp)
    }

    @Test
    fun `freeze banner names the missed day and can be closed`() {
        show(
            inProgress.copy(freezes = 1),
            banner = HomeBanner.FreezeUsed(listOf(LocalDate.of(2027, 1, 4)), savedStreak = 10),
        )

        compose.onNodeWithText("A freeze saved your 10-day streak").assertExists()
        compose.onNodeWithText("You missed Monday. 1 freeze left.").assertExists()
        compose.onNodeWithContentDescription("Dismiss").performClick()

        compose.runOnIdle { assertEquals(listOf("close banner"), calls) }
    }

    @Test
    fun `freeze banner covers two missed days`() {
        val days = listOf(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 5))
        show(inProgress, banner = HomeBanner.FreezeUsed(days, savedStreak = 14))

        compose.onNodeWithText("2 freezes saved your 14-day streak").assertExists()
        compose.onNodeWithText("You missed Monday and Tuesday. 0 freezes left.").assertExists()
    }

    @Test
    fun `lost streak shows the best one on the banner and in the row`() {
        val lost = HomeHabit(habit(1, "Read"), streak = 0, isDone = false, bestStreak = 12)
        show(
            inProgress.copy(groups = listOf(HomeGroup(TimeOfDay.MORNING, listOf(lost)))),
            banner = HomeBanner.StreakLost(best = 12, lastDay = LocalDate.of(2027, 1, 1)),
        )

        compose.onNodeWithText("Fresh start. Your best: 12 days").assertExists()
        compose.onNodeWithText("One check-in gets you going again.").assertExists()
        compose.onNodeWithText("Best: 12 days").assertExists()
    }

    @Test
    fun `all done sheet counts the habits and the days and can be closed`() {
        show(inProgress, celebration = inProgress.copy(streak = 12))

        compose.onNodeWithText("That's all 2 for today").assertExists()
        compose.onNodeWithText("12 days and counting. See you tomorrow.").assertExists()
        compose.onNodeWithText("Close").performScrollTo().performClick()

        compose.runOnIdle { assertEquals(listOf("close celebration"), calls) }
    }

    /** The screen is 800 dp high, with a status bar of 24 dp and 3 buttons of 48 dp. */
    @Test
    fun `the list stays between the system bars and its last row clears the add button`() {
        val rows = (1L..12L).map { HomeHabit(habit(it, "Habit $it"), streak = 0, isDone = false) }
        show(inProgress.copy(groups = listOf(HomeGroup(TimeOfDay.MORNING, rows))))
        compose.runOnIdle {
            val dp = view.resources.displayMetrics.density
            val bars = WindowInsetsCompat.Builder()
                .setInsets(
                    WindowInsetsCompat.Type.statusBars(),
                    Insets.of(0, (24 * dp).toInt(), 0, 0),
                )
                .setInsets(
                    WindowInsetsCompat.Type.navigationBars(),
                    Insets.of(0, 0, 0, (48 * dp).toInt()),
                )
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, bars)
        }

        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("Habit 12")).performTouchInput { swipeUp() }

        val listBounds = list.getUnclippedBoundsInRoot()
        listBounds.top.assertIsEqualTo(24.dp, "top of the list")
        listBounds.bottom.assertIsEqualTo(752.dp, "bottom of the list")
        val lastCheck = compose.onNodeWithContentDescription("Habit 12").getUnclippedBoundsInRoot()
        val add = compose.onNodeWithContentDescription("Add a habit").getUnclippedBoundsInRoot()
        add.bottom.assertIsEqualTo(732.dp, "bottom of the add button")
        assertTrue("$lastCheck is behind $add", lastCheck.bottom <= add.top)
    }

    private lateinit var view: View

    private fun show(
        home: Home,
        banner: HomeBanner? = null,
        celebration: Home? = null,
    ) = compose.setContent {
        view = LocalView.current
        val feedback = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                haptics += hapticFeedbackType
            }
        }
        CompositionLocalProvider(LocalHapticFeedback provides feedback) {
            HabitTrackerTheme {
                HomeContent(
                    uiState = HomeUiState.Content(home, banner, celebration),
                    onCheckedChange = { id, checked -> calls += "check $id $checked" },
                    onAddHabit = { calls += "add" },
                    onOpenHabit = { calls += "open $it" },
                    onOpenSettings = { calls += "settings" },
                    onBannerClose = { calls += "close banner" },
                    onCelebrationClose = { calls += "close celebration" },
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
