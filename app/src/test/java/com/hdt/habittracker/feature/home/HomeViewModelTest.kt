package com.hdt.habittracker.feature.home

import android.app.Application
import android.content.Intent
import android.os.Looper
import com.hdt.habittracker.core.time.TodayTicker
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.CheckInUseCase
import com.hdt.habittracker.domain.CoveredDay
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.Home
import com.hdt.habittracker.domain.HomeBanner
import com.hdt.habittracker.domain.HomeHabit
import com.hdt.habittracker.domain.HomeNotice
import com.hdt.habittracker.domain.ObserveHomeUseCase
import com.hdt.habittracker.domain.TimeOfDay
import com.hdt.habittracker.domain.UserProperty
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Uses runCurrent(), never advanceUntilIdle(): the ticker waits for the next midnight forever. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HomeViewModelTest {

    private val clock = FakeClock(Instant.parse("2026-12-03T17:00:00Z"), ZoneId.of("America/New_York"))
    private val habits = FakeHabitRepository()
    private val checkIns = FakeCheckInRepository(clock)
    private val notices = FakeHomeNoticeRepository()
    private val analytics = FakeAnalytics()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `is loading until the data arrives`() = runTest {
        assertEquals(HomeUiState.Loading, createViewModel().uiState.value)
    }

    @Test
    fun `has no groups when there is no habit`() = runTest {
        val viewModel = startViewModel()

        assertEquals(LocalDate.of(2026, 12, 3), viewModel.home.date)
        assertTrue(viewModel.home.groups.isEmpty())
    }

    @Test
    fun `groups habits by time of day in order and hides empty groups`() = runTest {
        habits.stored.value = listOf(
            habit(1, TimeOfDay.ANYTIME),
            habit(2, TimeOfDay.EVENING),
            habit(3, TimeOfDay.MORNING),
            habit(4, TimeOfDay.EVENING),
        )

        val viewModel = startViewModel()

        assertEquals(
            listOf(
                TimeOfDay.MORNING to listOf(3L),
                TimeOfDay.EVENING to listOf(2L, 4L),
                TimeOfDay.ANYTIME to listOf(1L),
            ),
            viewModel.home.groups.map { group -> group.timeOfDay to group.habits.map { it.habit.id } },
        )
    }

    @Test
    fun `leaves out archived habits`() = runTest {
        habits.stored.value = listOf(habit(1).copy(archivedAt = clock.now), habit(2))

        val viewModel = startViewModel()

        assertEquals(listOf(2L), viewModel.home.habits.map { it.habit.id })
        assertEquals(1, viewModel.home.totalCount)
    }

    @Test
    fun `checking in marks the habit done and counts it`() = runTest {
        habits.stored.value = listOf(habit(1), habit(2))
        val viewModel = startViewModel()

        viewModel.onCheckedChange(habitId = 1, checked = true)
        runCurrent()

        assertEquals(listOf(true, false), viewModel.home.habits.map { it.isDone })
        assertEquals(listOf(1, 0), viewModel.home.habits.map { it.streak })
        assertEquals(1, viewModel.home.doneCount)
        assertEquals(2, viewModel.home.totalCount)
    }

    @Test
    fun `undoing removes only the check-in of today`() = runTest {
        habits.stored.value = listOf(habit(1))
        checkIns.checkIn(1)
        clock.now = Instant.parse("2026-12-04T17:00:00Z")
        checkIns.checkIn(1)
        val viewModel = startViewModel()
        assertEquals(2, viewModel.home.habits.single().streak)

        viewModel.onCheckedChange(habitId = 1, checked = false)
        runCurrent()

        assertEquals(listOf(LocalDate.of(2026, 12, 3)), checkIns.stored.value.map { it.localDate })
        assertEquals(false, viewModel.home.habits.single().isDone)
        assertEquals(1, viewModel.home.habits.single().streak)
    }

    @Test
    fun `a double tap before the list updates keeps one check-in`() = runTest {
        habits.stored.value = listOf(habit(1))
        val viewModel = startViewModel()

        repeat(2) { viewModel.onCheckedChange(habitId = 1, checked = true) }
        runCurrent()

        assertEquals(1, checkIns.stored.value.size)
        assertEquals(1, viewModel.home.doneCount)
    }

    // The overall streak is held by habit 2, so habit 1 gets no freeze for the day it skipped.
    @Test
    fun `habit streaks take the check-ins of archived habits into account`() = runTest {
        habits.stored.value = listOf(habit(1), habit(2).copy(archivedAt = clock.now))
        checkIns.checkIn(1)
        checkIns.checkIn(2)
        clock.now = Instant.parse("2026-12-04T17:00:00Z")
        checkIns.checkIn(2)
        clock.now = Instant.parse("2026-12-05T17:00:00Z")

        val viewModel = startViewModel()

        assertEquals(0, viewModel.home.habits.single().streak)
    }

    @Test
    fun `overall streak counts archived habits and spends a freeze on a missed day`() = runTest {
        habits.stored.value = listOf(habit(1), habit(2).copy(archivedAt = clock.now))
        checkIns.checkIn(2)
        clock.now = Instant.parse("2026-12-05T17:00:00Z")

        val viewModel = startViewModel()

        assertEquals(1, viewModel.home.streak)
        assertEquals(0, viewModel.home.freezes)
        assertEquals(setOf(LocalDate.of(2026, 12, 3)), viewModel.home.doneDays)
        assertEquals(
            mapOf(LocalDate.of(2026, 12, 4) to CoveredDay.FREEZE),
            viewModel.home.coveredDays,
        )
    }

    @Test
    fun `starts a new day after midnight`() = runTest {
        habits.stored.value = listOf(habit(1))
        checkIns.checkIn(1)
        val viewModel = startViewModel()
        assertEquals(1, viewModel.home.doneCount)

        clock.now = Instant.parse("2026-12-04T05:00:00Z") // 00:00
        RuntimeEnvironment.getApplication().sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()

        assertEquals(LocalDate.of(2026, 12, 4), viewModel.home.date)
        assertEquals(0, viewModel.home.doneCount)
        assertEquals(1, viewModel.home.habits.single().streak)
    }

    @Test
    fun `the freeze banner stays until it is closed and is gone after a restart`() = runTest {
        habits.stored.value = listOf(habit(1))
        checkIns.checkIn(1)
        clock.now = Instant.parse("2026-12-05T17:00:00Z")
        val missedDay = LocalDate.of(2026, 12, 4)
        val viewModel = startViewModel()
        val banner = HomeBanner.FreezeUsed(listOf(missedDay), savedStreak = 1)
        assertEquals(banner, viewModel.content.banner)

        viewModel.onCheckedChange(habitId = 1, checked = true)
        runCurrent()
        assertEquals(banner, viewModel.content.banner)
        assertNull(startViewModel().content.banner)

        viewModel.onBannerClose()
        runCurrent()
        assertNull(viewModel.content.banner)
    }

    @Test
    fun `the next saved day gets its own banner`() = runTest {
        habits.stored.value = listOf(habit(1))
        checkIns.checkIn(1)
        notices.markShown(HomeNotice.FREEZE_USED, setOf(LocalDate.of(2026, 11, 30)))
        clock.now = Instant.parse("2026-12-05T17:00:00Z")

        assertEquals(
            HomeBanner.FreezeUsed(listOf(LocalDate.of(2026, 12, 4)), savedStreak = 1),
            startViewModel().content.banner,
        )
    }

    @Test
    fun `the freeze banner of yesterday is gone after midnight`() = runTest {
        habits.stored.value = listOf(habit(1))
        checkIns.checkIn(1)
        clock.now = Instant.parse("2026-12-05T17:00:00Z")
        checkIns.checkIn(1)
        val viewModel = startViewModel()
        assertTrue(viewModel.content.banner is HomeBanner.FreezeUsed)

        clock.now = Instant.parse("2026-12-06T17:00:00Z")
        RuntimeEnvironment.getApplication().sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()

        assertEquals(LocalDate.of(2026, 12, 6), viewModel.home.date)
        assertNull(viewModel.content.banner)
    }

    @Test
    fun `a closed lost streak stays closed after a restart`() = runTest {
        habits.stored.value = listOf(habit(1))
        checkIns.checkIn(1)
        clock.now = Instant.parse("2026-12-08T17:00:00Z")
        val lost = HomeBanner.StreakLost(best = 1, lastDay = LocalDate.of(2026, 12, 3))
        startViewModel()
        val viewModel = startViewModel()
        assertEquals(lost, viewModel.content.banner)
        assertEquals(1, viewModel.home.habits.single().bestStreak)

        viewModel.onBannerClose()
        runCurrent()

        assertNull(viewModel.content.banner)
        assertNull(startViewModel().content.banner)
    }

    @Test
    fun `an empty home does not use up the freeze banner`() = runTest {
        checkIns.checkIn(1)
        clock.now = Instant.parse("2026-12-05T17:00:00Z")

        assertNull(startViewModel().content.banner)
        assertTrue(notices.stored.value.isEmpty())
    }

    @Test
    fun `the last check-in of the day celebrates once a day`() = runTest {
        habits.stored.value = listOf(habit(1), habit(2))
        val viewModel = startViewModel()

        viewModel.onCheckedChange(habitId = 1, checked = true)
        runCurrent()
        assertNull(viewModel.content.celebration)

        viewModel.onCheckedChange(habitId = 2, checked = true)
        runCurrent()
        assertEquals(2, viewModel.content.celebration?.doneCount)

        viewModel.onCelebrationClose()
        viewModel.onCheckedChange(habitId = 2, checked = false)
        runCurrent()
        viewModel.onCheckedChange(habitId = 2, checked = true)
        runCurrent()
        assertEquals(2, viewModel.home.doneCount)
        assertNull(viewModel.content.celebration)

        clock.now = Instant.parse("2026-12-04T17:00:00Z")
        val tomorrow = startViewModel()
        listOf(1L, 2L).forEach { tomorrow.onCheckedChange(habitId = it, checked = true) }
        runCurrent()
        assertEquals(LocalDate.of(2026, 12, 4), tomorrow.content.celebration?.date)
    }

    // The first check-in of the onboarding has its own celebration.
    @Test
    fun `opening home with everything done does not celebrate`() = runTest {
        habits.stored.value = listOf(habit(1))
        checkIns.checkIn(1)

        assertNull(startViewModel().content.celebration)
    }

    @Test
    fun `a used freeze is logged once, also after a restart`() = runTest {
        habits.stored.value = listOf(habit(1), habit(2))
        checkIns.checkIn(1)
        clock.now = Instant.parse("2026-12-05T17:00:00Z")
        val used = listOf(AnalyticsEvent.FreezeUsed(days = 1, streak = 1))

        val viewModel = startViewModel()
        viewModel.onCheckedChange(habitId = 1, checked = true)
        runCurrent()
        assertEquals(used, analytics.named("freeze_used"))

        startViewModel()
        assertEquals(used, analytics.named("freeze_used"))
    }

    @Test
    fun `a lost streak is logged once while its banner stays open`() = runTest {
        habits.stored.value = listOf(habit(1))
        checkIns.checkIn(1)
        clock.now = Instant.parse("2026-12-08T17:00:00Z")
        val lost = listOf(AnalyticsEvent.StreakLost(best = 1))

        repeat(2) {
            assertTrue(startViewModel().content.banner is HomeBanner.StreakLost)
            assertEquals(lost, analytics.named("streak_lost"))
        }

        // Undoing the check-in of a new streak brings the same banner back.
        val viewModel = startViewModel()
        viewModel.onCheckedChange(habitId = 1, checked = true)
        runCurrent()
        viewModel.onCheckedChange(habitId = 1, checked = false)
        runCurrent()
        assertTrue(viewModel.content.banner is HomeBanner.StreakLost)
        assertEquals(lost, analytics.named("streak_lost"))
    }

    @Test
    fun `the number of active habits is a user property`() = runTest {
        habits.stored.value = listOf(habit(1), habit(2).copy(archivedAt = clock.now))
        startViewModel()
        checkIns.checkIn(1)
        runCurrent()
        habits.restore(2)
        runCurrent()

        assertEquals(
            listOf(UserProperty.HabitCount(1), UserProperty.HabitCount(2)),
            analytics.properties.toList(),
        )
    }

    private fun createViewModel() = HomeViewModel(
        observeHome = ObserveHomeUseCase(habits, checkIns, clock),
        todayTicker = TodayTicker(RuntimeEnvironment.getApplication(), clock),
        checkIns = checkIns,
        habits = habits,
        notices = notices,
        checkIn = CheckInUseCase(checkIns, ObserveHomeUseCase(habits, checkIns, clock), notices, analytics),
        analytics = analytics,
    )

    private fun TestScope.startViewModel(): HomeViewModel {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private val HomeViewModel.content: HomeUiState.Content
        get() = uiState.value as HomeUiState.Content

    private val HomeViewModel.home: Home
        get() = content.home

    private val Home.habits: List<HomeHabit>
        get() = groups.flatMap { it.habits }

    private fun habit(id: Long, timeOfDay: TimeOfDay = TimeOfDay.MORNING) = Habit(
        id = id,
        name = "Habit $id",
        emoji = "💧",
        colorIndex = 0,
        timeOfDay = timeOfDay,
        sortOrder = id.toInt(),
        createdDate = LocalDate.of(2026, 12, 1),
    )
}
