package com.hdt.habittracker.feature.settings

import android.app.Application
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.ads.PlusBilling
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.paywall.Paywall
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.PlusStatus
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * SPEC-MONETIZATION sections 2 and 7: the switch of the test tools works while Settings stays open
 * below them, so the Plus card has to follow it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlusCardSwitchTest {

    private object NoRemote : RemoteValues {
        override suspend fun fetchAndActivate() = Unit
        override suspend fun active() = emptyMap<String, String>()
    }

    private val main = UnconfinedTestDispatcher()
    private val config = ConfigRepository(NoRemote, InMemoryPreferences(), isDebug = true)

    private val billing = object : BillingRepository by PlusBilling() {
        override val plusStatus = MutableStateFlow<PlusStatus>(PlusStatus.Free)
    }

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.openSettings(): PlusViewModel {
        val analytics = FakeAnalytics()
        val viewModel = PlusViewModel(
            billing,
            config,
            Paywall(config, billing, FakeHabitRepository(), analytics),
            analytics,
            FakeClock(Instant.parse("2027-01-06T12:00:00Z"), ZoneOffset.UTC),
        )
        backgroundScope.launch { viewModel.card.collect {} }
        runCurrent()
        return viewModel
    }

    @Test
    fun `turning the paywall off hides Get Plus in the open Settings`() = runTest(main) {
        val settings = openSettings()
        assertEquals(PlusCard.Offer, settings.card.value)

        config.setMonetizationOff(true)
        runCurrent()

        assertEquals(PlusCard.Hidden, settings.card.value)
    }

    @Test
    fun `turning the paywall on again brings Get Plus back in the open Settings`() = runTest(main) {
        config.setMonetizationOff(true)
        val settings = openSettings()
        assertEquals(PlusCard.Hidden, settings.card.value)

        config.setMonetizationOff(false)
        runCurrent()

        assertEquals(PlusCard.Offer, settings.card.value)
    }
}
