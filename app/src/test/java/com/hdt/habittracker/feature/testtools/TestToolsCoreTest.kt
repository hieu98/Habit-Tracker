package com.hdt.habittracker.feature.testtools

import android.app.Application
import org.robolectric.annotation.Config
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.AdStepState
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.FakeAnalytics
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** SPEC-MONETIZATION section 7: what the test tools read and change. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TestToolsCoreTest {

    private object NoRemote : RemoteValues {
        override suspend fun fetchAndActivate() = Unit
        override suspend fun active() = emptyMap<String, String>()
    }

    private fun AppConfig.splashNetworks() = adSplash.steps.map { it.network }.distinct()

    @Test
    fun `a picked network applies from the next start of the app`() = runTest {
        val repository = ConfigRepository(NoRemote, InMemoryPreferences(), isDebug = true)
        repository.newStart()
        assertEquals(4, repository.stored().splashNetworks().size)

        repository.pickNetwork(AdNetworkId.PANGLE)
        assertEquals(4, repository.stored().splashNetworks().size)

        repository.newStart()
        val next = repository.stored()
        assertEquals(listOf(AdNetworkId.PANGLE), next.splashNetworks())
        assertEquals(listOf(AdNetworkId.PANGLE), next.adInterNav.steps.map { it.network })
        assertTrue(next.adAppOpenResume.steps.isEmpty())

        repository.pickNetwork(null)
        repository.newStart()
        assertEquals(4, repository.stored().splashNetworks().size)
    }

    @Test
    fun `a release build ignores a picked network`() = runTest {
        val preferences = InMemoryPreferences()
        ConfigRepository(NoRemote, preferences, isDebug = true).pickNetwork(AdNetworkId.UNITY)

        val release = ConfigRepository(NoRemote, preferences, isDebug = false)

        assertEquals(4, release.stored().splashNetworks().size)
    }

    @Test
    fun `the switch turns ads and the paywall off at once`() = runTest {
        val repository = ConfigRepository(NoRemote, InMemoryPreferences(), isDebug = true)
        assertTrue(repository.current().adsEnabled)

        repository.setMonetizationOff(true)
        assertEquals(false, repository.current().adsEnabled)
        assertEquals(false, repository.current().paywallEnabled)

        repository.setMonetizationOff(false)
        assertTrue(repository.current().adsEnabled)
    }

    @Test
    fun `every step of a slot has a state`() = runTest {
        val network = FakeAdNetwork(isReady = false)
        val manager = AdManager(
            listOf(network),
            InMemoryPreferences(),
            FakeAnalytics(),
            FakeClock(Instant.EPOCH, ZoneId.of("UTC")),
            TestScope(UnconfinedTestDispatcher(testScheduler)),
        )
        val config = AppConfig()
        suspend fun splash() = manager.stepStates(config).filter { it.slot == "ad_splash" }

        assertEquals(listOf(AdStepState.NotRequested, AdStepState.NotRequested), splash().map { it.state })

        manager.prepareAppOpen(
            config.copy(adSplash = config.adSplash.copy(totalTimeoutMs = 3_000)),
            // Virtual time, so that the splash gives up.
            testScheduler.timeSource.markNow(),
        )
        assertEquals(AdStepState.Loading, splash().first().state)

        network.isReady = true
        assertEquals(AdStepState.Ready, splash().first().state)

        network.isReady = false
        network.failed += splash().first().adUnit
        assertEquals(AdStepState.Error("load failed"), splash().first().state)
    }

    @Test
    fun `the release build has no test tools`() {
        val release = File("src/release").walk().filter { it.isFile }.toList()
        assertEquals(listOf("TestToolsEntry.kt"), release.map { it.name })
        assertTrue("fun TestToolsEntry() = Unit" in release.single().readText())
        val inMain = File("src/main").walk().filter { it.isFile }
            .filter { "test_tools" in it.readText() || "Test tools\"" in it.readText() }
        assertEquals(emptyList<File>(), inMain.toList())
    }
}
