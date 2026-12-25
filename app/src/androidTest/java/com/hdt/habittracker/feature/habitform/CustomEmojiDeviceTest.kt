package com.hdt.habittracker.feature.habitform

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.turnOffMonetization
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/** The real app with its real database. Removes the habit it adds. */
@RunWith(AndroidJUnit4::class)
class CustomEmojiDeviceTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val habits: HabitRepository by lazy { GlobalContext.get().get() }
    private val name = "Custom emoji device test"
    private val family = "👨‍👩‍👧"

    @After
    fun removeHabit() = runBlocking {
        storedHabits().forEach { habits.delete(it.id) }
    }

    @Test
    fun emojiOutsideTheList_isStoredAndShownOnHome() {
        openNewHabit()
        compose.onNode(hasSetTextAction()).performTextInput(name)
        compose.onNodeWithText("Change emoji").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Use your own emoji").performClick()
        emojiField().assertIsFocused()

        // A flag of a country that does not exist: the device has no picture for it.
        listOf("a", "🎸🎸", "🇽🇽").forEach {
            emojiField().performTextReplacement(it)
            compose.onNodeWithText("Use this emoji").performClick()
            waitUntilDisplayed("Use one emoji")
        }

        emojiField().performTextReplacement(family)
        compose.onNodeWithText("Use this emoji").performClick()
        compose.waitUntil(TIMEOUT) { !compose.onNodeWithText("Use this emoji").isDisplayed() }

        compose.onNodeWithText("Change emoji").performScrollTo().performClick()
        compose.onNode(hasText(family) and isSelected()).performClick()
        compose.waitUntil(TIMEOUT) {
            !compose.onNodeWithContentDescription("Use your own emoji").isDisplayed()
        }
        compose.onNodeWithText("Save habit").performScrollTo().performClick()

        compose.waitUntil(TIMEOUT) { compose.onNode(hasScrollToNodeAction()).isDisplayed() }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription(name))
        assertEquals(listOf(family), runBlocking { storedHabits() }.map { it.emoji })
        assertTrue("no emoji in the row", colorsInEmojiTile() > 20)
    }

    /**
     * Emoji newer than the system font of an older phone. The app still draws them in the field, so
     * it has to take them. Needs a phone with Google Play services when its Android is that old.
     */
    @Test
    fun newerEmojiThatTheFieldDraws_isAccepted() {
        openNewHabit()
        listOf("🫠", "😮‍💨").forEach { emoji ->
            compose.onNodeWithText("Change emoji").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Use your own emoji").performClick()
            emojiField().performTextReplacement(emoji)

            assertTrue("$emoji was rejected", isAccepted())
            compose.onNodeWithText(emoji).assertExists()
        }
    }

    /** Tries again for a while: right after the app starts its emoji may still be loading. */
    private fun isAccepted(): Boolean {
        repeat(10) {
            compose.onNodeWithText("Use this emoji").performClick()
            compose.waitForIdle()
            if (!compose.onNodeWithText("Use this emoji").isDisplayed()) return true
            Thread.sleep(500)
        }
        return false
    }

    /** The row hides its emoji from the semantics tree, so only the pixels tell that it is there. */
    private fun colorsInEmojiTile(): Int {
        val row = compose.onNodeWithText(name).captureToImage().toPixelMap()
        // The 28 dp emoji is centered 36 dp from the left: 12 of padding, 24 of half a tile.
        val dp = compose.density.density
        val center = (36 * dp).toInt()
        val radius = (12 * dp).toInt()
        return (-radius..radius).flatMap { y ->
            (-radius..radius).map { x -> row[center + x, row.height / 2 + y] }
        }.distinct().size
    }

    private fun openNewHabit() {
        val isEmpty = { compose.onNodeWithText("Add your first habit").isDisplayed() }
        val addButton = compose.onNodeWithContentDescription("Add a habit")
        compose.waitUntil(TIMEOUT) { isEmpty() || addButton.isDisplayed() }
        if (isEmpty()) {
            compose.onNodeWithText("Add your first habit").performClick()
        } else {
            addButton.performClick()
        }
        compose.onNodeWithText("Write your own").performClick()
    }

    private fun emojiField() = compose.onNodeWithContentDescription("Pick one from your keyboard")

    private fun waitUntilDisplayed(text: String) =
        compose.waitUntil(TIMEOUT) { compose.onNodeWithText(text).isDisplayed() }

    private suspend fun storedHabits(): List<Habit> =
        habits.observeHabits().first().filter { it.name == name }

    companion object {
        private const val TIMEOUT = 5_000L

        /** The activity opens on Home only when the onboarding is done. */
        @BeforeClass
        @JvmStatic
        fun finishOnboarding() = runBlocking {
            turnOffMonetization()
            GlobalContext.get().get<OnboardingRepository>().setDone()
        }
    }
}
