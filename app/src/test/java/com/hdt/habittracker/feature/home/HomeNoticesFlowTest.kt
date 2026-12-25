package com.hdt.habittracker.feature.home

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.core.ads.noAds
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.CheckIn
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.domain.TimeOfDay
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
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

/** The real activity on Wednesday, Jan 6, 2027: screens 06, 08, 09 and 10 from check-ins to pixels. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp")
class HomeNoticesFlowTest {

    private val zone = ZoneId.of("America/New_York")
    private val clock = FakeClock(noon(LocalDate.of(2027, 1, 6)), zone)
    private val habits = FakeHabitRepository()
    private val checkIns = FakeCheckInRepository(clock)

    private val koin = object : ExternalResource() {
        override fun before() {
            startKoin {
                androidContext(RuntimeEnvironment.getApplication())
                val fakes = module {
                    single<Clock> { clock }
                    single<HabitRepository> { habits }
                    single<CheckInRepository> { checkIns }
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
    fun `a freeze used on Monday shows a banner that X closes`() {
        // Ten days up to Sunday, Monday missed, Tuesday done.
        openHome(days(from = LocalDate.of(2026, 12, 25), count = 10) + LocalDate.of(2027, 1, 5))

        compose.onNodeWithText("A freeze saved your 10-day streak").assertExists()
        compose.onNodeWithText("You missed Monday. 1 freeze left.").assertExists()

        compose.onNodeWithContentDescription("Dismiss").performClick()

        compose.onNodeWithText("A freeze saved your 10-day streak").assertDoesNotExist()
        compose.onNodeWithText("0 of 1 done").assertExists()
    }

    @Test
    fun `a lost streak shows a fresh start banner that X closes`() {
        openHome(days(from = LocalDate.of(2026, 12, 20), count = 12))

        compose.onNodeWithText("Fresh start. Your best: 12 days").assertExists()
        compose.onNodeWithText("One check-in gets you going again.").assertExists()
        compose.onNodeWithText("Best: 12 days").assertExists()

        compose.onNodeWithContentDescription("Dismiss").performClick()

        compose.onNodeWithText("Fresh start. Your best: 12 days").assertDoesNotExist()
        compose.onNodeWithText("Best: 12 days").assertExists()
    }

    @Test
    fun `the last check-in opens the celebration once and Close returns home`() {
        openHome(emptyList())

        compose.onNodeWithContentDescription("Read").performClick()
        compose.onNodeWithText("That's all for today").assertExists()
        compose.onNodeWithText("Close").performScrollTo().performClick()
        compose.onNodeWithText("That's all for today").assertDoesNotExist()

        compose.onNodeWithContentDescription("Read").performClick()
        compose.onNodeWithText("0 of 1 done").assertExists()
        compose.onNodeWithContentDescription("Read").performClick()
        compose.onNodeWithText("1 of 1 done").assertExists()
        compose.onNodeWithText("That's all for today").assertDoesNotExist()
    }

    @Test
    fun `a new user sees no missed day on Home`() {
        openHome(emptyList(), createdDate = LocalDate.of(2027, 1, 6))

        compose.onAllNodesWithContentDescription("missed", substring = true).assertCountEquals(0)
        listOf("Sunday", "Monday", "Tuesday").forEach {
            compose.onNodeWithContentDescription("$it, not started").assertExists()
        }
        compose.onNodeWithContentDescription("Wednesday, today, not done yet").assertExists()
        compose.onNodeWithContentDescription("Thursday, coming up").assertExists()
    }

    @Test
    fun `a new user sees no missed day in the celebration`() {
        openHome(emptyList(), createdDate = LocalDate.of(2027, 1, 6))

        compose.onNodeWithContentDescription("Read").performClick()
        compose.onNodeWithText("That's all for today").assertExists()

        // Home is still there behind the sheet, so every day is found twice.
        compose.onAllNodesWithContentDescription("Wednesday, done").assertCountEquals(2)
        compose.onAllNodesWithContentDescription("missed", substring = true).assertCountEquals(0)
        listOf("Sunday", "Monday", "Tuesday").forEach {
            compose.onAllNodesWithContentDescription("$it, not started").assertCountEquals(2)
        }
    }

    /** Check-ins first: Home has no banner while it has no habit. */
    private fun openHome(
        doneDays: List<LocalDate>,
        createdDate: LocalDate = LocalDate.of(2026, 12, 20),
    ) {
        checkIns.stored.value = doneDays.map {
            CheckIn(habitId = 1, localDate = it, zoneId = zone.id, instant = noon(it))
        }
        habits.stored.value = listOf(
            Habit(
                id = 1,
                name = "Read",
                emoji = "📖",
                colorIndex = 4,
                timeOfDay = TimeOfDay.MORNING,
                sortOrder = 0,
                createdDate = createdDate,
            ),
        )
        compose.onNodeWithText("Read").assertExists()
    }

    private fun days(from: LocalDate, count: Int) = List(count) { from.plusDays(it.toLong()) }

    private fun noon(date: LocalDate) = date.atTime(LocalTime.NOON).atZone(zone).toInstant()
}
