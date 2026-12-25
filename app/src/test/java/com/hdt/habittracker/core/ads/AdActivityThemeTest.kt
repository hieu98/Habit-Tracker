package com.hdt.habittracker.core.ads

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.TypedValue
import android.view.ContextThemeWrapper
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** SPEC-MONETIZATION 3.5.1: no color of the app above or below an ad of AdMob. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30, 35], application = Application::class)
class AdActivityThemeTest {

    private val app = RuntimeEnvironment.getApplication()
    private val themed = ContextThemeWrapper(
        app,
        app.packageManager.getActivityInfo(
            ComponentName(app, "com.google.android.libraries.ads.mobile.sdk.common.AdActivity"),
            0,
        ).themeResource,
    )

    /** Null when the theme does not have it. A boolean is 0 for false. */
    private fun value(attribute: Int): Int? {
        val value = TypedValue()
        return if (themed.theme.resolveAttribute(attribute, value, true)) value.data else null
    }

    /** How the window reaches the edges and where the ad sits is measured on the phone. */
    @Test
    fun `the window of the ad is full screen and opaque and never darkened`() {
        assertEquals(
            mapOf(
                "windowFullscreen" to true,
                "windowIsTranslucent" to false,
                "forceDarkAllowed" to false,
            ),
            mapOf(
                "windowFullscreen" to value(android.R.attr.windowFullscreen)?.let { it != 0 },
                "windowIsTranslucent" to (value(android.R.attr.windowIsTranslucent)?.let { it != 0 } ?: false),
                "forceDarkAllowed" to value(android.R.attr.forceDarkAllowed)?.let { it != 0 },
            ),
        )
    }

    @Test
    fun `the window behind the ad is black`() {
        val attributes = themed.obtainStyledAttributes(intArrayOf(android.R.attr.windowBackground))
        val background = checkNotNull(attributes.getDrawable(0))
        attributes.recycle()

        val screen = Bitmap.createBitmap(100, 200, Bitmap.Config.ARGB_8888)
        background.setBounds(0, 0, 100, 200)
        background.draw(Canvas(screen))

        assertEquals("#FF000000", "#%08X".format(screen.getPixel(5, 5)))
    }
}
