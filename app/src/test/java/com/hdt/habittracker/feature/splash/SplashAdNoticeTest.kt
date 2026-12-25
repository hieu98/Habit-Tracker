package com.hdt.habittracker.feature.splash

import android.app.Application
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeOnboardingRepository
import java.time.Instant
import java.time.ZoneId
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val NOTICE = "An ad may show after this screen"

/** SPEC-MONETIZATION 3.5 and DESIGN screen 01: the line at the bottom of the splash. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp")
class SplashAdNoticeTest {

    @get:Rule
    val compose = createComposeRule()

    private val clock = FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York"))
    private var splash by mutableStateOf<SplashViewModel?>(null)
    private lateinit var view: View

    @Before
    fun setUp() {
        // The loading bar moves until the splash is gone.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            view = LocalView.current
            HabitTrackerTheme {
                splash?.let { key(it) { SplashScreen(onLoaded = {}, viewModel = it) } }
            }
        }
    }

    /** Values of the last start of the app, until [finishFetch]. */
    private class Remote(var stored: Map<String, String>) : RemoteValues {
        private val fetch = CompletableDeferred<Map<String, String>>()

        override suspend fun fetchAndActivate() {
            stored = fetch.await()
        }

        override suspend fun active() = stored

        fun finishFetch(values: Map<String, String> = stored) {
            fetch.complete(values)
        }
    }

    /** One start of the app. Two of them with the same [saved] are on the same phone. */
    private fun openSplash(
        remote: Remote = Remote(emptyMap()),
        saved: InMemoryPreferences = InMemoryPreferences(),
        network: FakeAdNetwork = FakeAdNetwork(isReady = false),
        noMonetization: Boolean? = null,
        isNewStart: Boolean = true,
        isOnline: Boolean = true,
    ) {
        compose.runOnUiThread {
            splash = SplashViewModel(
                noMonetization = noMonetization,
                isNewStart = isNewStart,
                onboarding = FakeOnboardingRepository(),
                config = ConfigRepository(remote, saved, isDebug = true),
                ads = AdManager(
                    listOf(network),
                    saved,
                    FakeAnalytics(),
                    clock,
                    CoroutineScope(Dispatchers.Unconfined),
                ),
                timeSource = TimeSource.Monotonic,
                network = { isOnline },
            )
        }
        settle()
    }

    /** Twice, because the main looper can leave new work for Compose. */
    private fun settle() = repeat(2) {
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
    }

    private fun assertNotice(isShown: Boolean) = compose.onNodeWithText(NOTICE).run {
        if (isShown) assertExists() else assertDoesNotExist()
    }

    @Test
    fun `the line is at the bottom, 24 dp above the navigation bar`() {
        openSplash()
        compose.runOnUiThread {
            val bars = WindowInsetsCompat.Builder()
                .setInsets(
                    WindowInsetsCompat.Type.navigationBars(),
                    Insets.of(0, 0, 0, (48 * view.resources.displayMetrics.density).toInt()),
                )
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, bars)
        }
        settle()

        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val line = compose.onNodeWithText(NOTICE).getUnclippedBoundsInRoot()
        assertEquals((root.bottom - 72.dp).value, line.bottom.value, 1f)
        assertEquals("in the middle", ((root.left + root.right) / 2).value, ((line.left + line.right) / 2).value, 1f)
    }

    @Test
    fun `the line is there before the new config, and stays when that turns ads off`() {
        val remote = Remote(emptyMap())
        openSplash(remote)
        assertNotice(true)

        compose.runOnUiThread { remote.finishFetch(mapOf("ads_enabled" to "false")) }
        settle()

        assertNotice(true)
    }

    @Test
    fun `no line when ads were off, also after the new config turns them on`() {
        openSplash()
        assertNotice(true)

        val remote = Remote(mapOf("ads_enabled" to "false"))
        openSplash(remote)
        assertNotice(false)

        compose.runOnUiThread { remote.finishFetch(emptyMap()) }
        settle()
        assertNotice(false)
    }

    @Test
    fun `no line with ad_splash off, without a network, or when Android brings the activity back`() {
        openSplash()
        assertNotice(true)

        openSplash(Remote(mapOf("ad_splash" to """{"enable": false}""")))
        assertNotice(false)
        openSplash(isOnline = false)
        assertNotice(false)
        openSplash(isNewStart = false)
        assertNotice(false)
    }

    @Test
    fun `no line before the start number of the config`() {
        val saved = InMemoryPreferences()
        val config = mapOf("ad_splash" to """{"from_session": 2}""")

        openSplash(Remote(config).apply { finishFetch() }, saved)
        assertNotice(false)

        openSplash(Remote(config).apply { finishFetch() }, saved)
        assertNotice(true)
    }

    @Test
    fun `no line until min_gap_ms after the last ad`() {
        val saved = InMemoryPreferences()
        val network = FakeAdNetwork()
        openSplash(Remote(emptyMap()).apply { finishFetch() }, saved, network)
        assertEquals(1, network.showCount)

        clock.now = clock.now.plusSeconds(29)
        openSplash(saved = saved)
        assertNotice(false)

        clock.now = clock.now.plusSeconds(1)
        openSplash(saved = saved)
        assertNotice(true)
    }

    @Test
    fun `no line with no_monetization, from the intent or saved`() {
        val saved = InMemoryPreferences()
        openSplash(saved = saved, noMonetization = true)
        assertNotice(false)
        openSplash(saved = saved)
        assertNotice(false)

        openSplash(saved = saved, noMonetization = false)
        assertNotice(true)
    }
}
