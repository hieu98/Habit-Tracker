package com.hdt.habittracker

import android.graphics.Color
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Looks at the real screen: the system may paint behind the navigation bar whatever the app asks. */
@RunWith(AndroidJUnit4::class)
class NavigationBarDeviceTest {

    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private lateinit var originalNightMode: String

    @Before
    fun withoutAds() = runBlocking { turnOffMonetization() }

    @Before
    fun rememberNightMode() {
        val answer = shell("cmd uimode night")
        originalNightMode = listOf("yes", "auto").firstOrNull { it in answer } ?: "no"
    }

    @After
    fun restoreNightMode() {
        shell("cmd uimode night $originalNightMode")
    }

    @Test
    fun navigationBar_inLightMode_hasAppBackground() = assertNavigationBarColor(nightMode = "no")

    @Test
    fun navigationBar_inDarkMode_hasAppBackground() = assertNavigationBarColor(nightMode = "yes")

    private fun assertNavigationBarColor(nightMode: String) {
        val expected = 0xFFF4F5F8.toInt()
        shell("cmd uimode night $nightMode")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // The splash screen and the theme change take a moment to leave the screen.
            val deadline = SystemClock.uptimeMillis() + 10_000
            var actual: Int
            do {
                SystemClock.sleep(200)
                var barHeight = 0
                scenario.onActivity { activity ->
                    barHeight = ViewCompat.getRootWindowInsets(activity.window.decorView)
                        ?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
                }
                actual = barColor(barHeight)
            } while (!actual.isCloseTo(expected) && SystemClock.uptimeMillis() < deadline)

            if (!actual.isCloseTo(expected)) {
                fail("Navigation bar is ${hex(actual)}, app background is ${hex(expected)}")
            }
        }
    }

    /** Near the left edge, away from the buttons and the gesture handle. */
    private fun barColor(barHeight: Int): Int {
        val screen = automation.takeScreenshot() ?: return Color.TRANSPARENT
        return screen.getPixel(screen.width * 3 / 100, screen.height - 1 - barHeight / 2)
    }

    private fun Int.isCloseTo(other: Int): Boolean =
        abs(Color.red(this) - Color.red(other)) <= 3 &&
            abs(Color.green(this) - Color.green(other)) <= 3 &&
            abs(Color.blue(this) - Color.blue(other)) <= 3

    private fun hex(color: Int) = "#%08X".format(color)

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }
}
