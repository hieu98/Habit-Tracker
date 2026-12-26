package com.hdt.habittracker.feature.archive

import android.app.Application
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitLimit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.TimeOfDay
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp")
class ArchivedHabitsScreenTest {

    private val clock =
        FakeClock(Instant.parse("2027-01-20T17:00:00Z"), ZoneId.of("America/New_York"))
    private val habits = FakeHabitRepository()

    private val koin = object : ExternalResource() {
        override fun before() {
            startKoin {
                androidContext(RuntimeEnvironment.getApplication())
                val fakes = module {
                    single<Clock> { clock }
                    single<HabitRepository> { habits }
                    single<CheckInRepository> { FakeCheckInRepository(clock) }
                    // Without a splash the config is not read yet, and restoring would wait for it.
                    single<HabitLimit> { HabitLimit { true } }
                }
                modules(appModule, fakes)
            }
        }

        override fun after() = stopKoin()
    }

    private val compose = createComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(koin).around(compose)

    private var backs = 0

    @Test
    fun `shows the empty state while no habit is archived`() {
        show(habit(1, "Read", isArchived = false))

        compose.onNodeWithText("Nothing archived").assertExists()
        compose.onNodeWithText("Habits you put away will wait here.").assertExists()
        compose.onNodeWithText("Read").assertDoesNotExist()
        compose.onNodeWithText("Restore").assertDoesNotExist()
    }

    @Test
    fun `restore brings back only the habit of that row`() {
        show(
            habit(1, "Read", isArchived = true),
            habit(2, "Walk", isArchived = true),
            habit(3, "Stretch", isArchived = false),
        )
        compose.onNodeWithText("Read").assertExists()
        compose.onNodeWithText("Stretch").assertDoesNotExist()
        compose.onNodeWithText("Nothing archived").assertDoesNotExist()

        restore("Walk")

        compose.onNodeWithText("Walk").assertDoesNotExist()
        compose.onNodeWithText("Read").assertExists()
        assertEquals(
            listOf(
                habit(1, "Read", isArchived = true),
                habit(2, "Walk", isArchived = false),
                habit(3, "Stretch", isArchived = false),
            ),
            habits.stored.value,
        )
    }

    @Test
    fun `restoring the last habit leaves the empty state`() {
        show(habit(1, "Read", isArchived = true))

        compose.onNodeWithText("Restore").performClick()

        compose.onNodeWithText("Nothing archived").assertExists()
    }

    @Test
    fun `the back button leaves the screen`() {
        show()

        compose.onNodeWithContentDescription("Back").performClick()

        compose.runOnIdle { assertEquals(1, backs) }
    }

    private fun show(vararg stored: Habit) {
        habits.stored.value = stored.toList()
        compose.setContent {
            HabitTrackerTheme { ArchivedHabitsScreen(onBack = { backs++ }) }
        }
    }

    /** Taps the button that is drawn at the height of [name]. */
    private fun restore(name: String) {
        val row = compose.onNodeWithText(name, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val center = (row.top + row.bottom) / 2
        val buttons = compose.onAllNodesWithText("Restore")
        val index = buttons.fetchSemanticsNodes().indices.single {
            val button = buttons[it].getUnclippedBoundsInRoot()
            center > button.top && center < button.bottom
        }
        buttons[index].performClick()
    }

    private fun habit(id: Long, name: String, isArchived: Boolean) = Habit(
        id = id,
        name = name,
        emoji = "📖",
        colorIndex = 4,
        timeOfDay = TimeOfDay.MORNING,
        sortOrder = id.toInt(),
        createdDate = LocalDate.of(2027, 1, 10),
        archivedAt = if (isArchived) FakeHabitRepository.ARCHIVED_AT else null,
    )
}
