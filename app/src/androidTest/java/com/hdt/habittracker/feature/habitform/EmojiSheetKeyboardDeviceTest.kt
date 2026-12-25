package com.hdt.habittracker.feature.habitform

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.turnOffMonetization
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * Taps the screen like a user, with the real keyboard and real time.
 *
 * No Compose rule on purpose: it replaces the clock of the app, and then the sheet does not end up
 * in the wrong place. Saves no habit.
 */
@RunWith(AndroidJUnit4::class)
class EmojiSheetKeyboardDeviceTest {

    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation

    @Test
    fun emojiFieldAndButton_areAboveTheKeyboard_whenTheNameKeyboardWasUp() {
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Add your first habit", "Add a habit")
            tap("Write your own")
            tap("Habit name")
            assertTrue("no keyboard for the name", waitFor { keyboardTop() } != null)

            tap("Change emoji")
            tap("Use your own emoji")

            val keyboardTop = checkNotNull(waitFor { keyboardTop() }) { "no keyboard for the emoji" }
            // The window of the sheet can end above the keyboard and cuts off what is below it.
            val windowBottom = checkNotNull(automation.rootInActiveWindow).bounds().bottom
            val visibleBottom = minOf(keyboardTop, windowBottom)
            listOf("Pick one from your keyboard", "Use this emoji").forEach { label ->
                val bounds = boundsOf(label)
                assertTrue(
                    "\"$label\" is hidden: $bounds, visible down to $visibleBottom",
                    !bounds.isEmpty && bounds.top >= 0 && bounds.bottom <= visibleBottom,
                )
            }
        }
    }

    private fun tap(vararg labels: String) {
        val bounds = boundsOf(*labels)
        val output = automation.executeShellCommand("input tap ${bounds.centerX()} ${bounds.centerY()}")
        // Reading to the end waits for the command.
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
        // Lets the sheet and the keyboard finish sliding: a half open one gives a wrong answer.
        SystemClock.sleep(SETTLE)
    }

    /** Bounds on the screen of the first node with one of [labels] as text or description. */
    private fun boundsOf(vararg labels: String): Rect {
        val node = waitFor {
            automation.rootInActiveWindow?.find { node ->
                node.text?.toString() in labels || node.contentDescription?.toString() in labels
            }
        }
        return checkNotNull(node) { "not on the screen: ${labels.joinToString()}" }.bounds()
    }

    private fun keyboardTop(): Int? = automation.windows
        .firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        ?.let { window -> Rect().also { window.getBoundsInScreen(it) }.top }

    private fun AccessibilityNodeInfo.bounds(): Rect = Rect().also { getBoundsInScreen(it) }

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

    companion object {
        private const val TIMEOUT = 5_000L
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
