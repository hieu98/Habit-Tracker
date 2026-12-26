package com.hdt.habittracker.feature.onboarding

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.hdt.habittracker.core.ads.FakeNativeContent
import com.hdt.habittracker.core.ads.NativeSlot
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.domain.Goal
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * SPEC-MONETIZATION 3.9: the four goals with the native ad below them. Robolectric has no system
 * bars, so h728dp is the room of a 360×800dp phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h728dp")
class GoalLayoutTest {

    @get:Rule
    val compose = createComposeRule()

    private val slot = MutableStateFlow<NativeSlot>(NativeSlot.Loading)

    private fun show() = compose.setContent {
        HabitTrackerTheme {
            CompositionLocalProvider(LocalOnboardingAd provides { OnboardingAd(slot) }) {
                GoalStep(selected = Goal.SLEEP, onSelect = {}, onContinue = {}, onSkip = {})
            }
        }
    }

    private fun cards(): List<DpRect> = List(Goal.entries.size) {
        compose.onAllNodes(isSelectable())[it].getUnclippedBoundsInRoot()
    }

    private fun button() = compose.onNodeWithText("Continue").getUnclippedBoundsInRoot()

    private fun assertAllSeen() {
        val cards = cards()
        cards.forEach { assertTrue("was ${it.height}", it.height >= 55.5.dp && it.height < 92.dp) }
        // 16 dp of the button bar are above the button.
        assertTrue("${cards.last().bottom} under ${button().top}", cards.last().bottom <= button().top - 15.5.dp)
    }

    private fun assertLastCardPeeks() {
        val last = cards().last()
        val fold = button().top - 16.dp
        assertTrue("card ${last.top}..${last.bottom}, fold $fold", last.top < fold - 8.dp && last.bottom > fold)
    }

    private fun assertFullHeight() = cards().forEach { assertEquals(92f, it.height.value, 0.5f) }

    /** All goals are above the fold, or the fold goes clearly through one of them. */
    private fun assertAllSeenOrOneClearlyCut() {
        val cards = cards()
        // 16 dp of the button bar are above the button.
        val fold = button().top - 16.dp
        val allSeen = cards.last().bottom <= fold + 0.5.dp
        val oneCut = cards.any { it.top <= fold - 8.dp && it.bottom >= fold + 8.dp }
        assertTrue(
            "fold $fold, cards ${cards.joinToString { "${it.top}..${it.bottom}" }}",
            allSeen || oneCut,
        )
    }

    // 568, 592 and 600 dp are a 360×640dp phone without its status bar and navigation bar.

    @Test
    @Config(qualifiers = "w360dp-h568dp")
    fun `640dp phone with three buttons shows that there are more goals`() {
        show()

        assertAllSeenOrOneClearlyCut()
    }

    @Test
    @Config(qualifiers = "w360dp-h592dp")
    fun `640dp phone with a tall gesture bar shows that there are more goals`() {
        show()

        assertAllSeenOrOneClearlyCut()
    }

    @Test
    @Config(qualifiers = "w360dp-h600dp")
    fun `640dp phone with a low gesture bar shows that there are more goals`() {
        show()

        assertAllSeenOrOneClearlyCut()
    }

    @Test
    @Config(qualifiers = "w360dp-h568dp")
    fun `large text at 568dp shows that there are more goals`() {
        RuntimeEnvironment.setFontScale(1.3f)
        show()

        assertAllSeenOrOneClearlyCut()
    }

    @Test
    @Config(qualifiers = "w360dp-h600dp")
    fun `large text at 600dp shows that there are more goals`() {
        RuntimeEnvironment.setFontScale(1.3f)
        show()

        assertAllSeenOrOneClearlyCut()
    }

    @Test
    @Config(qualifiers = "w360dp-h680dp")
    fun `large text at 680dp shows that there are more goals`() {
        RuntimeEnvironment.setFontScale(1.3f)
        show()

        assertAllSeenOrOneClearlyCut()
    }

    @Test
    fun `with an ad all goals fit and do not change when it arrives`() {
        show()
        assertAllSeen()
        val loading = cards()

        slot.value = NativeSlot.Ready(FakeNativeContent())
        compose.waitForIdle()

        assertEquals(loading, cards())
    }

    @Test
    fun `the cards get their height back when the ad frame collapses`() {
        show()

        slot.value = NativeSlot.Hidden
        compose.waitForIdle()

        assertFullHeight()
    }

    @Test
    @Config(qualifiers = "w360dp-h1000dp")
    fun `a tall screen keeps the full height with an ad`() {
        show()

        assertFullHeight()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `a short screen without an ad keeps the full height`() {
        slot.value = NativeSlot.Hidden
        show()

        assertFullHeight()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `a short screen shows a part of the last goal`() {
        show()

        assertLastCardPeeks()
    }

    @Test
    fun `large text on a phone shows all goals or a part of the last one`() {
        RuntimeEnvironment.setFontScale(1.3f)
        show()

        val fold = button().top - 16.dp
        assertTrue(cards().last().top < fold - 8.dp)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `large text at 640dp shows that there are more goals`() {
        RuntimeEnvironment.setFontScale(1.3f)
        show()

        assertAllSeenOrOneClearlyCut()
    }
}
