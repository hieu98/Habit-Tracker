package com.hdt.habittracker.feature.splash

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.AdNetwork
import com.hdt.habittracker.core.ads.FakeAdNetwork
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.OnboardingRepository
import java.time.Clock
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SplashScreenTest {

    /** What Compose uses while animations are turned off in the system. */
    private object AnimationsOff : MotionDurationScale {
        override val scaleFactor = 0f
    }

    @get:Rule
    val compose = createComposeRule(effectContext = AnimationsOff)

    private val config = ConfigRepository(
        remote = object : RemoteValues {
            override suspend fun fetchAndActivate() = Unit
            override suspend fun active() = emptyMap<String, String>()
        },
        dataStore = object : DataStore<Preferences> {
            override val data = flowOf(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
                error("not used")
        },
        isDebug = true,
    )

    private val loaded = mutableListOf<Boolean>()

    @Test
    fun `without a network the splash stays for 2 seconds with animations turned off`() {
        openSplash(isOnline = false)

        compose.mainClock.advanceTimeBy(1_900)
        assertEquals(emptyList<Boolean>(), loaded)

        compose.mainClock.advanceTimeBy(300)
        assertEquals(listOf(true), loaded)
    }

    @Test
    fun `with a network the splash ends as soon as there is nothing to wait for`() {
        openSplash(isOnline = true)

        compose.mainClock.advanceTimeBy(100)
        assertEquals(listOf(true), loaded)
    }

    @Test
    fun `ads start after the first frame, once, also when the screen is built again`() {
        val admob = FakeAdNetwork(isReady = false)
        openSplash(isOnline = true, networks = listOf(admob))
        assertEquals("nothing before the first frame", emptyList<String>(), admob.calls)

        compose.mainClock.advanceTimeBy(200)
        assertEquals(listOf("initialize", "preload"), admob.calls)

        // Like turning the phone: the screen is new, the ViewModel is not.
        screen++
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(listOf("initialize", "preload"), admob.calls)
    }

    private var screen by mutableIntStateOf(0)

    private fun openSplash(isOnline: Boolean, networks: List<AdNetwork> = emptyList()) {
        val onboarding = object : OnboardingRepository {
            override val isDone = flowOf(true)
            override suspend fun setDone() = Unit
        }
        val ads = AdManager(
            networks = networks,
            dataStore = InMemoryPreferences(),
            analytics = FakeAnalytics(),
            clock = Clock.systemUTC(),
            scope = CoroutineScope(Dispatchers.Unconfined),
        )
        val viewModel = SplashViewModel(
            noMonetization = null,
            isNewStart = true,
            onboarding,
            config,
            ads,
            TimeSource.Monotonic,
            network = { isOnline },
        )
        compose.mainClock.autoAdvance = false
        compose.setContent {
            HabitTrackerTheme {
                key(screen) { SplashScreen(onLoaded = { loaded += it }, viewModel = viewModel) }
            }
        }
    }
}
