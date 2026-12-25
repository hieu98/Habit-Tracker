package com.hdt.habittracker

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Color
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hdt.habittracker.domain.OnboardingRepository
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * SPEC 8: the icons of the system bars are always dark, also while a dialog is open.
 *
 * Looks at the real pixels on purpose: the system can draw white icons although the window of the
 * dialog asks for dark ones, so reading the flags of the window proves nothing. Saves no habit.
 */
@RunWith(AndroidJUnit4::class)
class StatusBarIconsDeviceTest {

    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation

    @Test
    fun statusBarIcons_stayDark_whileAQuestionDialogIsOpen() = onNewHabitForm { barHeight ->
        tap("Evening")
        tap("Back")
        boundsOf("Leave without saving?")

        assertDarkIcons("Leave without saving?", barHeight)
    }

    @Test
    fun statusBarIcons_stayDark_whileTheTimePickerIsOpen() = onNewHabitForm { barHeight ->
        // The state of the reminder row. The row opens the time picker, the switch does not.
        tap("Off")
        boundsOf("Reminder time")

        assertDarkIcons("Reminder time", barHeight)
    }

    private fun onNewHabitForm(test: (barHeight: Int) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            tap("Add your first habit", "Add a habit")
            tap("Write your own")
            boundsOf("New habit")
            var barHeight = 0
            scenario.onActivity { activity ->
                barHeight = ViewCompat.getRootWindowInsets(activity.window.decorView)
                    ?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
            }
            assertTrue("no status bar on this device", barHeight > 0)
            // Without a dialog the icons are dark, so a failure below is about the dialog.
            assertDarkIcons("form without a dialog", barHeight)
            test(barHeight)
        }
    }

    /** Dark icons are darker than what is behind them, white icons are brighter. */
    private fun assertDarkIcons(where: String, barHeight: Int) {
        val screen = checkNotNull(automation.takeScreenshot()) { "no screenshot" }
        val pixels = (0 until barHeight).flatMap { y ->
            (0 until screen.width).map { x -> brightness(screen.getPixel(x, y)) }
        }
        val background = pixels.groupingBy { it }.eachCount().maxBy { it.value }.key
        val darker = pixels.count { it < background - CONTRAST }
        val brighter = pixels.count { it > background + CONTRAST }
        assertTrue(
            "$where: status bar icons are not dark. Behind them $background, " +
                "$darker darker pixels, $brighter brighter pixels",
            darker > brighter,
        )
    }

    private fun brightness(color: Int): Int =
        ((Color.red(color) + Color.green(color) + Color.blue(color)) / 3f).roundToInt()

    private fun tap(vararg labels: String) {
        val bounds = boundsOf(*labels)
        val output = automation.executeShellCommand("input tap ${bounds.centerX()} ${bounds.centerY()}")
        // Reading to the end waits for the command.
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
        // The dialog and the icons fade in.
        SystemClock.sleep(SETTLE)
    }

    /** Waits for a node with one of [labels] as text or description. */
    private fun boundsOf(vararg labels: String): Rect {
        val end = SystemClock.uptimeMillis() + TIMEOUT
        while (SystemClock.uptimeMillis() < end) {
            // Setting the info also clears the cache, which can hold old positions.
            automation.serviceInfo = automation.serviceInfo.apply {
                flags = flags or AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
            }
            val node = automation.rootInActiveWindow?.find {
                it.text?.toString() in labels || it.contentDescription?.toString() in labels
            }
            if (node != null) return Rect().also { node.getBoundsInScreen(it) }
            SystemClock.sleep(200)
        }
        error("not on the screen: ${labels.joinToString()}")
    }

    private fun AccessibilityNodeInfo.find(
        matches: (AccessibilityNodeInfo) -> Boolean,
    ): AccessibilityNodeInfo? {
        if (matches(this)) return this
        return (0 until childCount).firstNotNullOfOrNull { getChild(it)?.find(matches) }
    }

    companion object {
        private const val CONTRAST = 30

        /** Longer than the 3 seconds of the splash screen. */
        private const val TIMEOUT = 10_000L
        private const val SETTLE = 2_000L

        /** The activity opens on Home only when the onboarding is done. */
        @BeforeClass
        @JvmStatic
        fun finishOnboarding() = runBlocking {
            turnOffMonetization()
            GlobalContext.get().get<OnboardingRepository>().setDone()
        }
    }
}
