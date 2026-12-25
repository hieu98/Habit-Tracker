package com.hdt.habittracker.feature.habitdetail

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.CheckIn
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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
import org.robolectric.annotation.GraphicsMode

/** The real activity on Jan 20, 2027 with a habit created on Nov 20, 2026. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp")
class HabitDetailFlowTest {

    private val zone = ZoneId.of("America/New_York")
    private val today = LocalDate.of(2027, 1, 20)
    private val clock = FakeClock(noon(today), zone)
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
                modules(appModule, fakes)
            }
        }

        override fun after() = stopKoin()
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    // Koin has to run before the activity starts.
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(koin).around(compose)

    @Test
    fun `shows the numbers and the days of the current month`() {
        checkIn(18, 19)
        openDetail()

        compose.onNode(hasText("Streak now") and hasText("2")).assertExists()
        compose.onNode(hasText("Best streak") and hasText("2")).assertExists()
        compose.onNode(hasText("Last 30 days") and hasText("7%")).assertExists()
        compose.onNodeWithText("Morning · 8:00 AM").assertExists()
        compose.onNodeWithContentDescription("January 19, done").assertExists()
        compose.onNodeWithContentDescription("January 17, missed").assertExists()
        compose.onNodeWithContentDescription("January 20, today, not done yet").assertExists()
        compose.onNodeWithContentDescription("January 21, coming up").assertExists()
    }

    @Test
    fun `a habit without a day to measure shows a dash`() {
        openDetail(habit.copy(createdDate = today))

        compose.onNode(hasText("Last 30 days") and hasText("–")).assertExists()
        arrow("Previous month").assertIsNotEnabled()
        arrow("Next month").assertIsNotEnabled()
    }

    @Test
    fun `arrows stop at the month of creation and the current month`() {
        openDetail()
        arrow("Next month").assertIsNotEnabled()

        arrow("Previous month").performClick()
        compose.onNodeWithText("December 2026").assertExists()
        arrow("Next month").assertIsEnabled()

        arrow("Previous month").performClick()
        compose.onNodeWithText("November 2026").assertExists()
        arrow("Previous month").assertIsNotEnabled()
        compose.onNodeWithContentDescription("November 19").assertExists()
        compose.onNodeWithContentDescription("November 20, missed").assertExists()

        arrow("Next month").performClick()
        compose.onNodeWithText("December 2026").assertExists()
    }

    @Test
    fun `swiping stops at the month of creation and the current month`() {
        openDetail()

        swipe("January 13, missed") { swipeLeft() }
        compose.onNodeWithText("January 2027").assertExists()

        swipe("January 13, missed") { swipeRight() }
        compose.onNodeWithText("December 2026").assertExists()
        swipe("December 16, missed") { swipeRight() }
        compose.onNodeWithText("November 2026").assertExists()
        swipe("November 18") { swipeRight() }
        compose.onNodeWithText("November 2026").assertExists()

        swipe("November 18") { swipeLeft() }
        compose.onNodeWithText("December 2026").assertExists()
    }

    @Test
    fun `pencil and menu open the form, back returns to the same month and then home`() {
        openDetail()
        arrow("Previous month").performClick()
        compose.onNodeWithText("December 2026").assertExists()

        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("Edit habit").assertExists()
        pressBack()

        compose.onNodeWithText("December 2026").assertExists()
        compose.onNodeWithText("Edit").assertDoesNotExist() // The menu stays closed.
        compose.onNodeWithContentDescription("Edit").performClick()
        compose.onNodeWithText("Edit habit").assertExists()
        pressBack()

        compose.onNodeWithText("December 2026").assertExists()
        pressBack()
        compose.onNodeWithText("0 of 1 done").assertExists()

        // A new visit starts on the current month.
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithText("January 2027").assertExists()
    }

    @Test
    fun `the calendar tells days saved by a freeze or travel from missed days`() {
        checkInAroundTheWorld()
        openDetail()

        compose.onNodeWithContentDescription("January 10, done").assertExists()
        compose.onNodeWithContentDescription("January 11, saved by a freeze").assertExists()
        compose.onNodeWithContentDescription("January 14, saved by travel").assertExists()
        compose.onNodeWithContentDescription("January 17, missed").assertExists()
    }

    /** Another habit earns 2 freezes by Jan 7. They cover Jan 8 and Jan 11, but not Jan 13 on. */
    @Test
    fun `a day is only saved from the creation of the habit on and when no habit was done`() {
        checkIns.stored.value = listOf(1, 2, 3, 4, 5, 6, 7, 9, 10, 12)
            .map { checkInOn(it, habitId = 2) }
        openDetail(habit.copy(createdDate = LocalDate.of(2027, 1, 10)))

        compose.onNodeWithContentDescription("January 8").assertExists()
        compose.onNodeWithContentDescription("January 11, saved by a freeze").assertExists()
        compose.onNodeWithContentDescription("January 12, missed").assertExists()
        compose.onNodeWithContentDescription("January 13, missed").assertExists()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun `saved days have their own colors in the light theme`() {
        checkInAroundTheWorld()
        openDetail()

        assertDayColors(day = 13, background = "#FFFF9F45")
        assertDayColors(day = 17, background = "#FFE9EBF1")
        assertDayColors(day = 11, background = "#FFDDF2FC", text = "#FF0B4A68")
        assertDayColors(day = 14, background = "#FFE8E4FD", text = "#FF3D2E9E")
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun `saved days have their own colors in the dark theme`() {
        checkInAroundTheWorld()
        openDetail()

        assertDayColors(day = 13, background = "#FFFF9F45")
        assertDayColors(day = 17, background = "#FF282B43")
        assertDayColors(day = 11, background = "#FF17384A", text = "#FFBDE8FC")
        assertDayColors(day = 14, background = "#FF2E2A55", text = "#FFD3CBFF")
    }

    /**
     * The only freeze covers Jan 11 and the flight from Los Angeles to Tokyo covers Jan 14. Nothing
     * is left for Jan 17 to 19.
     */
    private fun checkInAroundTheWorld() {
        val losAngeles = ZoneId.of("America/Los_Angeles")
        val tokyo = ZoneId.of("Asia/Tokyo")
        checkIns.stored.value = listOf(
            checkInOn(10, zone = losAngeles),
            checkInOn(12, zone = losAngeles),
            checkInOn(13, zone = losAngeles),
            checkInOn(15, zone = tokyo),
            checkInOn(16, zone = tokyo),
        )
    }

    private fun checkInOn(dayOfJanuary: Int, habitId: Long = 1, zone: ZoneId = this.zone): CheckIn {
        val date = LocalDate.of(2027, 1, dayOfJanuary)
        return CheckIn(
            habitId = habitId,
            localDate = date,
            zoneId = zone.id,
            instant = date.atTime(LocalTime.NOON).atZone(zone).toInstant(),
        )
    }

    /** Reads the drawn screen: the background above the number, and any pixel for the number. */
    private fun assertDayColors(day: Int, background: String, text: String? = null) {
        val node = compose.onNode(hasContentDescription("January $day,", substring = true))
        node.performScrollTo()
        val bounds = node.fetchSemanticsNode().boundsInWindow
        val screen = compose.runOnIdle {
            val view = compose.activity.window.decorView
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                .also { view.draw(Canvas(it)) }
        }
        fun colorAt(x: Int, y: Int) = "#%08X".format(screen.getPixel(x, y))

        val inset = (4 * compose.density.density).toInt()
        assertEquals(
            "background of January $day",
            background,
            colorAt(bounds.center.x.toInt(), bounds.top.toInt() + inset),
        )
        if (text != null) {
            val drawn = (bounds.top.toInt() until bounds.bottom.toInt()).flatMap { y ->
                (bounds.left.toInt() until bounds.right.toInt()).map { x -> colorAt(x, y) }
            }
            assertTrue("number of January $day is not $text", text in drawn)
        }
    }

    private fun openDetail(stored: Habit = habit) {
        habits.stored.value = listOf(stored)
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithText("January 2027").assertExists()
    }

    private fun checkIn(vararg daysOfJanuary: Int) {
        checkIns.stored.value = daysOfJanuary.map {
            val date = LocalDate.of(2027, 1, it)
            CheckIn(habitId = 1, localDate = date, zoneId = zone.id, instant = noon(date))
        }
    }

    private fun arrow(label: String) =
        compose.onNodeWithContentDescription(label).performScrollTo()

    /** Starts on a day in the middle of the month and goes past the edge of its circle. */
    private fun swipe(day: String, gesture: androidx.compose.ui.test.TouchInjectionScope.() -> Unit) {
        compose.onNodeWithContentDescription(day).performScrollTo().performTouchInput(gesture)
        compose.waitForIdle()
    }

    private fun androidx.compose.ui.test.TouchInjectionScope.swipeLeft() =
        swipeLeft(startX = centerX, endX = centerX - 4 * width)

    private fun androidx.compose.ui.test.TouchInjectionScope.swipeRight() =
        swipeRight(startX = centerX, endX = centerX + 4 * width)

    private fun pressBack() {
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    }

    private fun noon(date: LocalDate) = date.atTime(LocalTime.NOON).atZone(zone).toInstant()

    private val habit = Habit(
        id = 1,
        name = "Read",
        emoji = "📖",
        colorIndex = 4,
        timeOfDay = TimeOfDay.MORNING,
        reminderTime = LocalTime.of(8, 0),
        sortOrder = 0,
        createdDate = LocalDate.of(2026, 11, 20),
    )
}
