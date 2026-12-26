package com.hdt.habittracker.feature.testtools

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.AdResult
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.ads.noAds
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.HabitRepository
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** SPEC-MONETIZATION section 7: the button that shows an interstitial. Debug unit tests only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-notnight")
class TestToolsAdButtonTest {

    @get:Rule
    val compose = createComposeRule()

    private var network = FakeAdNetwork()
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /** False takes the test tools away without their Close button, as a rotation does. */
    private var isOnScreen by mutableStateOf(true)

    @Before
    fun startApp() {
        startKoin {
            androidContext(RuntimeEnvironment.getApplication())
            val fakes = module {
                single<DataStore<Preferences>> { InMemoryPreferences() }
                single<HabitRepository> { FakeHabitRepository() }
                single {
                    AdManager(
                        listOf(network),
                        InMemoryPreferences(),
                        FakeAnalytics(),
                        FakeClock(Instant.parse("2027-01-06T12:00:00Z"), ZoneOffset.UTC),
                        scope,
                    )
                }
            }
            modules(appModule, noAds, fakes)
        }
    }

    @After
    fun stopApp() {
        scope.cancel()
        stopKoin()
    }

    /** Lets the time of the screen and of the main thread go by together. */
    private fun pass(millis: Long) {
        repeat((millis / 100).toInt()) {
            compose.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        }
        compose.waitForIdle()
    }

    private fun openTools() {
        compose.setContent { HabitTrackerTheme { if (isOnScreen) TestToolsEntry() } }
        compose.onNodeWithText("Test tools").performClick()
        compose.waitForIdle()
    }

    private fun showInterstitial() {
        compose.onNodeWithText("Show interstitial").performScrollTo().performClick()
        pass(500)
    }

    @Test
    fun `no fill says there is no ad to show`() {
        network.isReady = false
        network.hasFailed = true
        openTools()

        showInterstitial()
        pass(1_000)

        compose.onNodeWithText("No ad to show").assertExists()
        compose.onNodeWithText("Done").assertDoesNotExist()
    }

    @Test
    fun `an ad that cannot be shown says there is no ad to show`() {
        // Koin builds the AdManager only when the tools open.
        network = FakeAdNetwork(reportsShown = false)
        openTools()

        showInterstitial()
        assertEquals(1, network.showCount)
        network.finish(AdResult.Failed("show failed"))
        // Long enough for a next step that never answers to be given up.
        pass(4_000)

        compose.onNodeWithText("No ad to show").assertExists()
        compose.onNodeWithText("Done").assertDoesNotExist()
    }

    @Test
    fun `a ready interstitial shows without waiting for the app open ad`() {
        network.notReady += AppConfig().adAppOpenResume.steps
            .filter { it.network == AdNetworkId.ADMOB }
            .map { it.adUnit }
        openTools()

        showInterstitial()

        assertEquals(1, network.showCount)
        network.finish()
        pass(1_000)
        compose.onNodeWithText("Done").assertExists()
    }

    @Test
    fun `an interstitial that never loads is given up after 15 seconds`() {
        network.isReady = false
        openTools()

        showInterstitial()
        pass(16_000)

        compose.onNodeWithText("No ad to show").assertExists()
    }

    @Test
    fun `closing the tools while it loads shows no ad later`() {
        network.isReady = false
        openTools()
        showInterstitial()

        compose.onNodeWithText("Close").performScrollTo().performClick()
        pass(500)
        network.isReady = true
        pass(2_000)

        assertEquals(0, network.showCount)
    }

    @Test
    fun `tools that leave the screen while it loads show no ad later`() {
        network.isReady = false
        openTools()
        showInterstitial()

        isOnScreen = false
        pass(500)
        network.isReady = true
        pass(2_000)

        assertEquals(0, network.showCount)
    }
}
