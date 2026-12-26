package com.hdt.habittracker.feature.nointernet

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class NoInternetDialogTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    class RecordingActivity : Activity() {
        var movedToBack = 0

        override fun moveTaskToBack(nonRoot: Boolean): Boolean {
            movedToBack++
            return true
        }
    }

    @Test
    fun `back sends the app to the background and keeps the dialog`() {
        val activity = Robolectric.buildActivity(RecordingActivity::class.java).create().get()
        compose.setContent {
            CompositionLocalProvider(LocalActivity provides activity) {
                HabitTrackerTheme { NoInternetDialog(onTryAgain = {}) }
            }
        }
        compose.waitForIdle()

        compose.runOnUiThread { ShadowDialog.getLatestDialog().onBackPressed() }
        compose.waitForIdle()

        assertEquals(1, activity.movedToBack)
        compose.onNodeWithText("You're offline").assertIsDisplayed()
    }
}
