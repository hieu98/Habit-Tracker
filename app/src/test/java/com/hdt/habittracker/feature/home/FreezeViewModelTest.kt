package com.hdt.habittracker.feature.home

import android.app.Activity
import android.app.Application
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.AdResult
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.ads.PlusBilling
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.time.TodayTicker
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.ObserveHomeUseCase
import com.hdt.habittracker.domain.PlusStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Uses runCurrent(), never advanceUntilIdle(): the ticker waits for the next midnight forever. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FreezeViewModelTest {

    private val clock = FakeClock(Instant.parse("2026-12-03T17:00:00Z"), ZoneId.of("America/New_York"))
    private val checkIns = FakeCheckInRepository(clock)
    private val network = FakeAdNetwork()
    private val dispatcher = StandardTestDispatcher()
    private val isResumed = MutableStateFlow(true)
    private val remote = mutableMapOf<String, String>()
    private val today = LocalDate.of(2026, 12, 3)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `is full with 2 freezes`() = runTest(dispatcher) {
        // One to start with and one given.
        checkIns.freezeDates.value = listOf(today.minusDays(1))

        assertEquals(FreezeButton.FULL, open().button)
    }

    @Test
    fun `waits for tomorrow after todays freeze, and offers again on the next day`() = runTest(dispatcher) {
        checkIns.freezeDates.value = listOf(today)
        // The freeze of the start saves yesterday, so the card is not full.
        checkIns.stored.value = listOf(
            com.hdt.habittracker.domain.CheckIn(
                habitId = 1,
                localDate = today.minusDays(2),
                zoneId = clock.zoneId.id,
                instant = clock.now,
            ),
        )
        val viewModel = start()
        assertEquals(FreezeButton.TAKEN_TODAY, viewModel.uiState.value.button)

        clock.now = Instant.parse("2026-12-04T17:00:00Z")
        RuntimeEnvironment.getApplication().sendBroadcast(android.content.Intent(android.content.Intent.ACTION_DATE_CHANGED))
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        runCurrent()

        assertEquals(FreezeButton.WATCH, viewModel.uiState.value.button)
    }

    @Test
    fun `says that there is no video after 10 seconds`() = runTest(dispatcher) {
        network.isReady = false
        val viewModel = start()
        assertEquals(FreezeButton.LOADING, viewModel.uiState.value.button)

        advanceTimeBy(10_001)
        runCurrent()

        assertEquals(FreezeButton.NO_VIDEO, viewModel.uiState.value.button)
    }

    @Test
    fun `has no button when the video is turned off, but Plus adds without one`() = runTest(dispatcher) {
        remote["ads_enabled"] = "false"
        assertNull(open().button)

        val plus = start(PlusBilling())
        assertEquals(FreezeButton.ADD, plus.uiState.value.button)
        plus.onAdd()
        runCurrent()

        assertEquals(listOf(today), checkIns.freezeDates.value)
    }

    @Test
    fun `Plus opening the sheet with ads on starts no SDK and loads nothing`() = runTest(dispatcher) {
        val viewModel = start(PlusBilling())

        assertEquals(FreezeButton.ADD, viewModel.uiState.value.button)
        assertEquals(emptyList<String>(), network.calls)
    }

    @Test
    fun `a video watched to the end gives a freeze`() = runTest(dispatcher) {
        val viewModel = watch()
        // The video covers the app, so the waiting screen goes at once and does not give up later.
        isResumed.value = false
        assertFalse(viewModel.uiState.value.isWaiting)
        advanceTimeBy(2_001)
        runCurrent()
        assertEquals(FreezeButton.WATCH, viewModel.uiState.value.button)

        network.finish(AdResult.Shown(rewarded = true))
        runCurrent()

        assertEquals(listOf(today), checkIns.freezeDates.value)
        assertEquals(true, viewModel.uiState.value.isAdded)
        assertFalse(viewModel.uiState.value.isWaiting)
    }

    @Test
    fun `a video closed early gives nothing`() = runTest(dispatcher) {
        watch()

        network.finish(AdResult.Shown(rewarded = false))
        runCurrent()

        assertEquals(emptyList<LocalDate>(), checkIns.freezeDates.value)
    }

    @Test
    fun `a video that fails to open closes the waiting screen`() = runTest(dispatcher) {
        val silent = FakeAdNetwork(reportsShown = false)
        val viewModel = watch(silent)

        silent.finish(AdResult.Failed("broken"))
        runCurrent()

        assertFalse(viewModel.uiState.value.isWaiting)
        assertEquals(FreezeButton.NO_VIDEO, viewModel.uiState.value.button)
    }

    @Test
    fun `the waiting screen is gone after 3 seconds when the SDK does not answer`() = runTest(dispatcher) {
        val viewModel = watch(FakeAdNetwork(reportsShown = false))
        assertEquals(true, viewModel.uiState.value.isWaiting)

        advanceTimeBy(2_001)
        runCurrent()

        assertFalse(viewModel.uiState.value.isWaiting)
        assertEquals(FreezeButton.NO_VIDEO, viewModel.uiState.value.button)
    }

    /** Taps the button and waits for the video to be asked for. */
    private fun TestScope.watch(ads: FakeAdNetwork = network): FreezeViewModel {
        val viewModel = start(network = ads)
        viewModel.onWatch(Robolectric.buildActivity(Activity::class.java).setup().get(), isResumed)
        runCurrent()
        assertEquals(0, ads.showCount)
        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(1, ads.showCount)
        return viewModel
    }

    private fun TestScope.open() = start().uiState.value

    private fun TestScope.start(
        billing: BillingRepository = FreeBilling,
        network: FakeAdNetwork = this@FreezeViewModelTest.network,
    ): FreezeViewModel {
        val ads = AdManager(
            listOf(network),
            InMemoryPreferences(),
            FakeAnalytics(),
            clock,
            backgroundScope,
            billing,
        )
        val viewModel = FreezeViewModel(
            ObserveHomeUseCase(FakeHabitRepository(), checkIns, clock),
            TodayTicker(RuntimeEnvironment.getApplication(), clock),
            checkIns,
            billing,
            ads,
            ConfigRepository(
                object : RemoteValues {
                    override suspend fun fetchAndActivate() = Unit
                    override suspend fun active() = remote.toMap()
                },
                InMemoryPreferences(),
                isDebug = false,
            ),
            FakeAnalytics(),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.onSheetOpen()
        runCurrent()
        return viewModel
    }

    private object FreeBilling : BillingRepository by PlusBilling() {
        override val plusStatus = flowOf<PlusStatus>(PlusStatus.Free)
    }
}
