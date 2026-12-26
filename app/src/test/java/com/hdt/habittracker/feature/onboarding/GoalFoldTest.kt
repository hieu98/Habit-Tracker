package com.hdt.habittracker.feature.onboarding

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.hdt.habittracker.core.ads.NativeSlot
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.domain.Goal
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The fold of the goal step with an ad, at every height and not only at those of known phones. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h1000dp")
class GoalFoldTest {

    @get:Rule
    val compose = createComposeRule()

    private var screenHeight by mutableIntStateOf(0)

    private fun assertFoldAtEveryHeight() {
        val slot = MutableStateFlow<NativeSlot>(NativeSlot.Loading)
        compose.setContent {
            HabitTrackerTheme {
                CompositionLocalProvider(LocalOnboardingAd provides { OnboardingAd(slot) }) {
                    Box(Modifier.height(screenHeight.dp)) {
                        GoalStep(selected = Goal.SLEEP, onSelect = {}, onContinue = {}, onSkip = {})
                    }
                }
            }
        }
        val screens = (568..800 step 4).map { height ->
            screenHeight = height
            compose.waitForIdle()
            val fold = compose.onNodeWithText("Continue").getUnclippedBoundsInRoot().top - 16.dp
            val cards = List(Goal.entries.size) {
                compose.onAllNodes(isSelectable())[it].getUnclippedBoundsInRoot()
            }
            Triple(height, fold, cards)
        }
        // How low the cards get with this font size: 56 dp, or more with large text.
        val lowest = screens.minOf { (_, _, cards) -> cards.maxOf { it.height.value } }.dp
        val wrong = screens.mapNotNull { (height, fold, cards) ->
            val isAllSeen = cards.last().bottom <= fold + 0.5.dp
            val isOneCut = cards.any { it.top <= fold - 8.dp && it.bottom >= fold + 8.dp }
            val isTallEnough = cards.all { it.height >= 55.5.dp }
            // With three cards at their lowest and 8 dp more above the fold, the last one can peek.
            val canLastPeek = cards.first().top + (lowest + 8.dp) * 3 + 8.dp <= fold
            val isLastPeeking = cards.last().top <= fold - 7.5.dp
            "$height: fold $fold, $cards".takeUnless {
                (isAllSeen || isOneCut) && isTallEnough && (!canLastPeek || isLastPeeking)
            }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test
    fun `all goals are seen or the last one peeks whenever it can`() = assertFoldAtEveryHeight()

    @Test
    fun `all goals are seen or the last one peeks whenever it can with large text`() {
        RuntimeEnvironment.setFontScale(1.3f)
        assertFoldAtEveryHeight()
    }
}
