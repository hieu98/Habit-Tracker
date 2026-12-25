package com.hdt.habittracker.feature.splash

import android.app.Application
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.domain.OnboardingRepository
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

    @Test
    fun `the splash stays for 3 seconds with animations turned off`() {
        val loaded = mutableListOf<Boolean>()
        val onboarding = object : OnboardingRepository {
            override val isDone = flowOf(true)
            override suspend fun setDone() = Unit
        }
        val viewModel = SplashViewModel(onboarding)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            HabitTrackerTheme { SplashScreen(onLoaded = { loaded += it }, viewModel = viewModel) }
        }

        compose.mainClock.advanceTimeBy(2_900)
        assertEquals(emptyList<Boolean>(), loaded)

        compose.mainClock.advanceTimeBy(300)
        assertEquals(listOf(true), loaded)
    }
}
