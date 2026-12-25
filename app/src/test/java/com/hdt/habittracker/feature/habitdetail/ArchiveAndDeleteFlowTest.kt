package com.hdt.habittracker.feature.habitdetail

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.core.ads.noAds
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.SettingsRepository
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
import org.robolectric.shadows.ShadowDialog

/** The real activity: the menu of a habit, its delete dialog and the way back to Home. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp")
class ArchiveAndDeleteFlowTest {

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
                    single<OnboardingRepository> { FakeOnboardingRepository() }
                    single<HomeNoticeRepository> { FakeHomeNoticeRepository() }
                    single<SettingsRepository> { FakeSettingsRepository() }
                }
                modules(appModule, noAds, fakes)
            }
        }

        override fun after() = stopKoin()
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    // Koin has to run before the activity starts.
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(koin).around(compose)

    @Test
    fun `the menu offers edit, archive and delete`() {
        openMenu(read, walk)

        compose.onNodeWithText("Edit").assertExists()
        compose.onNodeWithText("Archive").assertExists()
        compose.onNodeWithText("Delete").assertExists()
    }

    @Test
    fun `archive goes home at once and undo brings the habit back`() {
        openMenu(read, walk)

        compose.onNodeWithText("Archive").performClick()

        compose.onNodeWithText("0 of 1 done").assertExists()
        compose.onNodeWithText("Walk").assertExists()
        compose.onNodeWithText("Read").assertDoesNotExist()

        compose.onNodeWithText("Undo").performClick()

        compose.onNodeWithText("0 of 2 done").assertExists()
        compose.onNodeWithText("Read").assertExists()
        compose.onNodeWithText("Undo").assertDoesNotExist()
        assertEquals(listOf(read, walk), habits.stored.value)
    }

    @Test
    fun `archiving the only habit can be undone from the empty home`() {
        openMenu(read)

        compose.onNodeWithText("Archive").performClick()
        compose.onNodeWithText("Add your first habit").assertExists()
        compose.onNodeWithText("Undo").performClick()

        compose.onNodeWithText("0 of 1 done").assertExists()
        compose.onNodeWithText("Read").assertExists()
    }

    @Test
    fun `delete asks first and then goes home without the habit`() {
        openDeleteDialog()
        assertEquals(listOf(read, walk), habits.stored.value)

        compose.onNodeWithText("Delete habit").performClick()

        compose.onNodeWithText("0 of 1 done").assertExists()
        compose.onNodeWithText("Read").assertDoesNotExist()
        assertEquals(listOf(walk), habits.stored.value)
    }

    @Test
    fun `cancel closes the delete dialog and changes nothing`() {
        openDeleteDialog()

        compose.onNodeWithText("Cancel").performClick()

        assertStillOnDetail()
    }

    @Test
    fun `back closes the delete dialog and changes nothing`() {
        openDeleteDialog()

        @Suppress("DEPRECATION")
        compose.runOnUiThread { ShadowDialog.getLatestDialog().onBackPressed() }

        assertStillOnDetail()
    }

    @Test
    fun `archive instead archives the habit and offers undo on home`() {
        openDeleteDialog()

        compose.onNodeWithText("Archive instead").performClick()

        compose.onNodeWithText("0 of 1 done").assertExists()
        compose.onNodeWithText("Undo").assertExists()
        assertEquals(
            listOf(read.copy(archivedAt = FakeHabitRepository.ARCHIVED_AT), walk),
            habits.stored.value,
        )
    }

    /** Opens the menu of "Read". */
    private fun openMenu(vararg stored: Habit) {
        habits.stored.value = stored.toList()
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithText("Streak now").assertExists()
        compose.onNodeWithContentDescription("More options").performClick()
    }

    private fun openDeleteDialog() {
        openMenu(read, walk)
        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Delete this habit?").assertExists()
    }

    private fun assertStillOnDetail() {
        compose.onNodeWithText("Delete this habit?").assertDoesNotExist()
        compose.onNodeWithText("Streak now").assertExists()
        assertEquals(listOf(read, walk), habits.stored.value)
    }

    private val read = habit(id = 1, name = "Read")
    private val walk = habit(id = 2, name = "Walk")

    private fun habit(id: Long, name: String) = Habit(
        id = id,
        name = name,
        emoji = "📖",
        colorIndex = 4,
        timeOfDay = TimeOfDay.MORNING,
        sortOrder = id.toInt(),
        createdDate = LocalDate.of(2027, 1, 10),
    )
}
