package com.hdt.habittracker.core.ui

import android.app.Application
import android.graphics.Insets
import android.view.WindowInsets
import android.view.WindowInsetsAnimation
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class SheetWindowTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** On Android 11 a keyboard animation that is cut off may never report its end. */
    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun `the sheet stays above the keyboard when the keyboard animation has no end`() {
        compose.setContent {
            HabitTrackerTheme {
                AppBottomSheet(onDismiss = {}) {
                    Text(
                        "field",
                        Modifier
                            .fillMaxWidth()
                            .height(100.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        val decor = checkNotNull(ShadowDialog.getLatestDialog().window).decorView
        val animation = WindowInsetsAnimation(WindowInsets.Type.ime(), null, 250)
        val bounds = WindowInsetsAnimation.Bounds(Insets.NONE, Insets.of(0, 0, 0, KEYBOARD))
        compose.runOnUiThread {
            decor.dispatchWindowInsetsAnimationPrepare(animation)
            decor.dispatchApplyWindowInsets(keyboard(KEYBOARD))
            decor.dispatchWindowInsetsAnimationStart(animation, bounds)
            decor.dispatchWindowInsetsAnimationProgress(keyboard(48), listOf(animation))
        }
        compose.waitForIdle()

        val bottom = compose.onNodeWithText("field").fetchSemanticsNode().boundsInWindow.bottom
        val visibleBottom = decor.height - KEYBOARD
        assertTrue("field ends at $bottom, visible down to $visibleBottom", bottom <= visibleBottom)
    }

    private fun keyboard(height: Int): WindowInsets = WindowInsets.Builder()
        .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, height))
        .setVisible(WindowInsets.Type.ime(), true)
        .build()

    private companion object {
        const val KEYBOARD = 600
    }
}
