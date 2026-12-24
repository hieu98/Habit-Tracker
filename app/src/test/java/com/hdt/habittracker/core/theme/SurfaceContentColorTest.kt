package com.hdt.habittracker.core.theme

import android.app.Application
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Icons and text of stock Material dialogs and sheets take the content color of their surface.
 * The keyboard icon of the time picker showed up in the red that is reserved for deleting.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SurfaceContentColorTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `content on a light dialog surface is ink, not danger`() {
        assertEquals(Color(0xFF15172B), contentColorOnDialog(darkTheme = false))
    }

    @Test
    fun `content on a dark dialog surface is ink, not danger`() {
        assertEquals(Color(0xFFF5F6FB), contentColorOnDialog(darkTheme = true))
    }

    private fun contentColorOnDialog(darkTheme: Boolean): Color {
        var color = Color.Unspecified
        compose.setContent {
            HabitTrackerTheme(darkTheme = darkTheme) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    color = LocalContentColor.current
                }
            }
        }
        compose.waitForIdle()
        return color
    }
}
