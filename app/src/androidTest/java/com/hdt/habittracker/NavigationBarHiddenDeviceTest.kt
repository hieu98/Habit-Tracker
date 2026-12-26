package com.hdt.habittracker

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inspector.WindowInspector
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.hdt.habittracker.domain.OnboardingRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/** SPEC-MONETIZATION 3.12: no navigation bar, but the status bar with dark icons. */
@RunWith(AndroidJUnit4::class)
class NavigationBarHiddenDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation = instrumentation.uiAutomation

    @Before
    fun homeWithoutAds() = runBlocking {
        turnOffMonetization()
        GlobalContext.get().get<OnboardingRepository>().setDone()
    }

    // CREATED puts another activity over MainActivity, as a full screen ad does.
    @Test
    fun navigationBarIsHidden_alsoAfterTheAppComesBack() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertBars(scenario)
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertBars(scenario)
        }
    }

    /** Real taps and real keyboard, no Compose rule. Saves no habit. */
    @Test
    @SdkSuppress(minSdkVersion = 29)
    fun navigationBarStaysHidden_withKeyboardSheetAndDialog() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            tap("Add your first habit", "Add a habit")
            tap("Write your own")

            tap("Habit name")
            assertTrue("no keyboard", waitFor { keyboardTop() } != null)
            shell("input text abc")
            back()
            assertTrue("keyboard still up", waitFor { if (keyboardTop() == null) true else null } == true)
            assertBars(scenario)

            tap("Change emoji")
            boundsOf("Use your own emoji")
            assertBarsOnOwnWindow(scenario, "sheet")
            back()
            assertBars(scenario)

            // The form has a name now, so leaving it asks first.
            back()
            boundsOf("Leave without saving?")
            assertBarsOnOwnWindow(scenario, "dialog")
            tap("Keep editing")
            assertBars(scenario)
        }
    }

    private fun assertBars(scenario: ActivityScenario<MainActivity>) {
        val deadline = SystemClock.uptimeMillis() + 10_000
        var isRight = false
        while (!isRight && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(200)
            scenario.onActivity { activity ->
                val view = activity.window.decorView
                isRight = view.hasOnlyStatusBar() &&
                    WindowCompat.getInsetsController(activity.window, view).isAppearanceLightStatusBars
            }
        }
        assertTrue("navigation bar shown or status bar wrong", isRight)
    }

    /** Looks once, after [SETTLE]: the focused window decides which bars are on the screen. */
    private fun assertBarsOnOwnWindow(scenario: ActivityScenario<MainActivity>, what: String) {
        SystemClock.sleep(SETTLE)
        var activityView: View? = null
        scenario.onActivity { activityView = it.window.decorView }
        var isRight = false
        instrumentation.runOnMainSync {
            val focused = WindowInspector.getGlobalWindowViews().firstOrNull { it.hasWindowFocus() }
            isRight = focused != null && focused !== activityView && focused.hasOnlyStatusBar()
        }
        assertTrue("$what: navigation bar shown or status bar hidden on its window", isRight)
    }

    private fun View.hasOnlyStatusBar(): Boolean {
        val insets = ViewCompat.getRootWindowInsets(this) ?: return false
        return !insets.isVisible(WindowInsetsCompat.Type.navigationBars()) &&
            insets.isVisible(WindowInsetsCompat.Type.statusBars())
    }

    private fun tap(vararg labels: String) {
        val bounds = boundsOf(*labels)
        shell("input tap ${bounds.centerX()} ${bounds.centerY()}")
    }

    private fun back() = shell("input keyevent BACK")

    private fun shell(command: String) {
        // Reading to the end waits for the command.
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
            .use { it.readBytes() }
        // Lets the sheet and the keyboard finish sliding.
        SystemClock.sleep(SETTLE)
    }

    /** Bounds on the screen of the first node with one of [labels] as text or description. */
    private fun boundsOf(vararg labels: String): Rect {
        val node = waitFor {
            automation.rootInActiveWindow?.find { node ->
                node.text?.toString() in labels || node.contentDescription?.toString() in labels
            }
        }
        return checkNotNull(node) { "not on the screen: ${labels.joinToString()}" }
            .let { found -> Rect().also { found.getBoundsInScreen(it) } }
    }

    private fun keyboardTop(): Int? = automation.windows
        .firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        ?.let { window -> Rect().also { window.getBoundsInScreen(it) }.top }

    private fun AccessibilityNodeInfo.find(
        matches: (AccessibilityNodeInfo) -> Boolean,
    ): AccessibilityNodeInfo? {
        if (matches(this)) return this
        return (0 until childCount).firstNotNullOfOrNull { getChild(it)?.find(matches) }
    }

    private fun <T : Any> waitFor(read: () -> T?): T? {
        val end = SystemClock.uptimeMillis() + TIMEOUT
        while (true) {
            // Setting the info also clears the cache, which can hold old positions.
            automation.serviceInfo = automation.serviceInfo.apply {
                flags = flags or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                    AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
            }
            read()?.let { return it }
            if (SystemClock.uptimeMillis() > end) return null
            SystemClock.sleep(200)
        }
    }

    private companion object {
        const val TIMEOUT = 5_000L
        const val SETTLE = 2_000L
    }
}
