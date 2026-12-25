package com.hdt.habittracker.feature.splash

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ContextThemeWrapper
import com.hdt.habittracker.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Android 11 and older fill the screen with the window background of the theme in the manifest until
 * the app draws its first frame. DESIGN screen 01: the splash is brand yellow in both themes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], application = Application::class)
class StartingWindowTest {

    @Test
    @Config(qualifiers = "notnight")
    fun `the window before the first frame is brand yellow in light theme`() = assertStartsYellow()

    @Test
    @Config(qualifiers = "night")
    fun `the window before the first frame is brand yellow in dark theme`() = assertStartsYellow()

    private fun assertStartsYellow() {
        val app = RuntimeEnvironment.getApplication()
        val activity = app.packageManager.getActivityInfo(ComponentName(app, MainActivity::class.java), 0)
        val attributes = ContextThemeWrapper(app, activity.themeResource)
            .obtainStyledAttributes(intArrayOf(android.R.attr.windowBackground))
        val background = checkNotNull(attributes.getDrawable(0))
        attributes.recycle()

        val screen = Bitmap.createBitmap(100, 200, Bitmap.Config.ARGB_8888)
        background.setBounds(0, 0, 100, 200)
        background.draw(Canvas(screen))

        // Near the corner, in case a logo is drawn in the middle.
        assertEquals("#FFFFCF33", "#%08X".format(screen.getPixel(5, 5)))
    }
}
