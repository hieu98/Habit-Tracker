package com.hdt.habittracker.core.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.hdt.habittracker.core.ads.FakeNativeContent
import com.hdt.habittracker.core.ads.NativeSlot
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.domain.Goal
import com.hdt.habittracker.feature.onboarding.GoalStep
import com.hdt.habittracker.feature.onboarding.LocalOnboardingAd
import com.hdt.habittracker.feature.onboarding.ONBOARDING_AD_TAG
import com.hdt.habittracker.feature.onboarding.OnboardingAd
import com.hdt.habittracker.feature.splash.SPLASH_AD_TAG
import com.hdt.habittracker.feature.splash.SplashContent
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** SPEC-MONETIZATION 3.12: the native ad touches the bottom and both sides of the screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h640dp-mdpi")
class NativeAdEdgeTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var view: View

    private fun navigationBar(height: Int) {
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, height))
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        compose.waitForIdle()
    }

    /** With 3 buttons, a gesture bar and a hidden bar. */
    private fun assertFlush(tag: String, adHeight: Dp? = null) {
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val heights = listOf(48, 24, 0).map { bar ->
            navigationBar(bar)
            val frame = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertEquals(root.left, frame.left)
            assertEquals(root.right, frame.right)
            assertEquals(root.bottom.value, frame.bottom.value, 1f)
            // The ad itself lies above the bar.
            (frame.bottom - frame.top) - bar.dp
        }
        heights.forEach { assertEquals(heights.first().value, it.value, 1f) }
        adHeight?.let { assertEquals(it.value, heights.first().value, 1f) }
    }

    @Test
    fun `is cream behind the navigation bar, under a gold line of 2dp`() {
        compose.setContent {
            view = LocalView.current
            HabitTrackerTheme {
                SplashContent(progress = { 0.5f }, mayShowAd = true, nativeAd = NativeSlot.Loading)
            }
        }
        navigationBar(48)
        val top = compose.onNodeWithTag(SPLASH_AD_TAG).getUnclippedBoundsInRoot().top.value.toInt()

        lateinit var bitmap: Bitmap
        compose.runOnUiThread {
            bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
        }

        // The density is 1, so a dp is a pixel.
        assertEquals(0xFFC99A14.toInt(), bitmap.getPixel(4, top + 1))
        assertEquals(0xFFFFF4D1.toInt(), bitmap.getPixel(4, top + 4))
        assertEquals(0xFFFFF4D1.toInt(), bitmap.getPixel(4, bitmap.height - 1))
    }

    @Test
    fun `on the splash, also with large text, and clear of the logo`() {
        RuntimeEnvironment.setFontScale(1.3f)
        compose.setContent {
            view = LocalView.current
            HabitTrackerTheme {
                SplashContent(progress = { 0.5f }, mayShowAd = true, nativeAd = NativeSlot.Loading)
            }
        }

        assertFlush(SPLASH_AD_TAG)

        navigationBar(48)
        val line = compose.onNodeWithText("An ad may show after this screen").getUnclippedBoundsInRoot()
        val frame = compose.onNodeWithTag(SPLASH_AD_TAG).getUnclippedBoundsInRoot()
        assertEquals(12f, (frame.top - line.bottom).value, 1f)
        val tagline = compose.onNodeWithText("Miss a day. Keep your streak.").getUnclippedBoundsInRoot()
        // The loading bar is 8 dp high, 24 dp under the tagline and its own 16 dp padding.
        assertTrue("$tagline over $line", tagline.bottom + 32.dp <= line.top)
        val name = compose.onNodeWithText("Habit Tracker").getUnclippedBoundsInRoot()
        assertTrue("name at ${name.top}", name.top > 24.dp)
    }

    @Test
    fun `on the onboarding, 16dp under the button and as high when the ad arrives`() {
        val slot = MutableStateFlow<NativeSlot>(NativeSlot.Loading)
        compose.setContent {
            view = LocalView.current
            HabitTrackerTheme {
                CompositionLocalProvider(LocalOnboardingAd provides { OnboardingAd(slot) }) {
                    GoalStep(selected = Goal.SLEEP, onSelect = {}, onContinue = {}, onSkip = {})
                }
            }
        }

        assertFlush(ONBOARDING_AD_TAG, adHeight = 212.dp)
        val button = compose.onNodeWithText("Continue").getUnclippedBoundsInRoot()
        val frame = compose.onNodeWithTag(ONBOARDING_AD_TAG).getUnclippedBoundsInRoot()
        assertTrue(frame.top - button.bottom >= 16.dp)

        slot.value = NativeSlot.Ready(FakeNativeContent())
        compose.waitForIdle()

        assertFlush(ONBOARDING_AD_TAG, adHeight = 212.dp)
    }
}
