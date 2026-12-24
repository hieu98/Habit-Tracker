package com.hdt.habittracker

import android.app.Application
import android.graphics.Color
import androidx.core.view.WindowCompat
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.HabitRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MainActivityTest {

    @Before
    fun setUp() {
        startKoin {
            androidContext(RuntimeEnvironment.getApplication())
            // Room would still be opening its file in the background when the next test starts.
            val withoutDatabase = module {
                single<HabitRepository> { FakeHabitRepository() }
                single<CheckInRepository> { FakeCheckInRepository(get()) }
            }
            modules(appModule, withoutDatabase)
        }
    }

    @After
    fun tearDown() = stopKoin()

    @Test
    @Config(qualifiers = "notnight")
    fun `navigation bar is transparent with dark icons in light theme`() {
        assertNavigationBar(darkIcons = true)
    }

    @Test
    @Config(qualifiers = "night")
    fun `navigation bar is transparent with light icons in dark theme`() {
        assertNavigationBar(darkIcons = false)
    }

    @Suppress("DEPRECATION")
    private fun assertNavigationBar(darkIcons: Boolean) {
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            val window = controller.setup().get().window

            assertEquals(Color.TRANSPARENT, window.navigationBarColor)
            assertFalse(window.isNavigationBarContrastEnforced)
            assertEquals(
                darkIcons,
                WindowCompat.getInsetsController(window, window.decorView)
                    .isAppearanceLightNavigationBars,
            )
        }
    }
}
