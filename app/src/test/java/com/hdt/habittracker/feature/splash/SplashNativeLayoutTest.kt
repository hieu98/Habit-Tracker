package com.hdt.habittracker.feature.splash

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.core.ads.FakeNativeContent
import com.hdt.habittracker.core.ads.NativeSlot
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** SPEC-MONETIZATION 3.11: the layout of the splash with its native ad. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h640dp")
class SplashNativeLayoutTest {

    @get:Rule
    val compose = createComposeRule()

    private var slot by mutableStateOf<NativeSlot>(NativeSlot.Loading)

    private fun bounds(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot()

    @Test
    fun `the ad is at the bottom under the line, covers no logo and moves nothing when it arrives`() {
        RuntimeEnvironment.setFontScale(1.3f)
        compose.setContent {
            HabitTrackerTheme { SplashContent(progress = { 0.5f }, mayShowAd = true, nativeAd = slot) }
        }
        val line = bounds(NOTICE)
        val tagline = bounds("Miss a day. Keep your streak.")
        val frame = compose.onNodeWithTag(SPLASH_AD_TAG).getUnclippedBoundsInRoot()

        assertEquals((compose.onRoot().getUnclippedBoundsInRoot().bottom - 8.dp).value, frame.bottom.value, 1f)
        assertEquals(200f, (frame.bottom - frame.top).value, 1f)
        assertEquals(8f, (frame.top - line.bottom).value, 1f)
        // The loading bar is 32 dp under the tagline.
        assertTrue(tagline.bottom + 32.dp <= line.top)
        assertTrue(bounds("Habit Tracker").top > 24.dp)

        slot = NativeSlot.Ready(FakeNativeContent())
        compose.waitForIdle()

        assertEquals(line, bounds(NOTICE))
        assertEquals(tagline, bounds("Miss a day. Keep your streak."))
    }

    private companion object {
        const val NOTICE = "An ad may show after this screen"
    }
}
