package com.hdt.habittracker

import android.app.Application
import android.graphics.Color
import androidx.core.view.WindowCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MainActivityTest {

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
