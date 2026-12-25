package com.hdt.habittracker.core.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * A dimming dialog window makes the status bar icons white on a real phone, see
 * StatusBarIconsDeviceTest. So the activity behind it has to get the scrim.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class DialogWindowTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var open by mutableStateOf(true)

    @Test
    fun `a dialog darkens the activity instead of dimming, until it closes`() {
        show { AppDialog(title = "Sure?", onDismiss = {}) {} }

        assertEquals("dims", 0, dialogFlags() and FLAG_DIM_BEHIND)
        assertEquals("behind the dialog", 102, brightnessOfActivity())

        compose.runOnIdle { open = false }
        assertEquals("after the dialog", 255, brightnessOfActivity())
    }

    @Test
    fun `the scrim covers the activity after a rotation`() {
        show { AppDialog(title = "Sure?", onDismiss = {}) {} }

        compose.runOnUiThread {
            // Seen where the content has not grown yet, as white as the content.
            compose.activity.window.setBackgroundDrawable(ColorDrawable(Color.WHITE))
            val view = compose.activity.window.decorView
            view.layout(0, 0, view.height * 2, view.width * 2)
        }

        assertEquals(102, brightnessOfActivity())
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun `a sheet has its own scrim, so the activity gets none`() {
        show { AppBottomSheet(onDismiss = {}) { Text("Sure?") } }

        assertEquals("dims", 0, dialogFlags() and FLAG_DIM_BEHIND)
        assertEquals(255, brightnessOfActivity())
    }

    private fun show(dialog: @Composable () -> Unit) {
        compose.setContent {
            HabitTrackerTheme {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.White))
                if (open) dialog()
            }
        }
        compose.onNodeWithText("Sure?").assertExists()
    }

    private fun dialogFlags(): Int =
        checkNotNull(ShadowDialog.getLatestDialog().window).attributes.flags

    private fun brightnessOfActivity(): Int = compose.runOnIdle {
        // The scrim fades in.
        shadowOf(compose.activity.mainLooper).idleFor(Duration.ofSeconds(1))
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        Color.red(bitmap.getPixel(view.width / 2, view.height / 2))
    }
}
