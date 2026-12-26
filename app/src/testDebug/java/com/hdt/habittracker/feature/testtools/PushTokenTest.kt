package com.hdt.habittracker.feature.testtools

import android.app.Application
import android.content.ClipboardManager
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PushTokenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the token is shown, can be copied and is not logged`() {
        compose.setContent { HabitTrackerTheme { PushTokenRow("abc123") } }

        compose.onNodeWithText("abc123").assertExists()
        compose.onNodeWithText("Copy push token").performClick()
        compose.waitForIdle()

        val clipboard = RuntimeEnvironment.getApplication().getSystemService(ClipboardManager::class.java)
        assertEquals("abc123", clipboard.primaryClip?.getItemAt(0)?.text.toString())
        assertEquals(false, ShadowLog.getLogs().any { "abc123" in it.msg })
    }
}
