package com.hdt.habittracker.feature.home

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.domain.Home
import java.time.LocalDate
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** DESIGN section 3: nothing but the add button has a shadow. Only a real device draws shadows. */
@RunWith(AndroidJUnit4::class)
class ArchivedSnackbarDeviceTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun snackbar_hasNoShadow() {
        val snackbars = SnackbarHostState()
        // No habits, so the add button and its own shadow are not on the screen.
        val home = Home(date = LocalDate.of(2026, 1, 7), groups = emptyList())
        compose.setContent {
            HabitTrackerTheme(darkTheme = false) {
                LaunchedEffect(Unit) {
                    snackbars.showSnackbar("Habit archived", "Undo", duration = SnackbarDuration.Indefinite)
                }
                HomeContent(
                    uiState = HomeUiState.Content(home),
                    onCheckedChange = { _, _ -> },
                    onAddHabit = {},
                    onOpenHabit = {},
                    onOpenSettings = {},
                    snackbars = snackbars,
                )
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()

        val undo = compose.onNodeWithText("Undo").fetchSemanticsNode().boundsInRoot
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        // A plain spot of the snackbar, between the message and the button.
        val x = with(compose.density) { undo.left - 16.dp.toPx() }.toInt()
        val inside = undo.center.y.toInt()
        val snackbarColor = pixels[x, inside]
        assertTrue("the snackbar was not drawn", !snackbarColor.isCloseTo(BACKGROUND))
        val below = (inside until pixels.height).first { !pixels[x, it].isCloseTo(snackbarColor) }

        // Skips the blended edge, then looks at the 6 dp right under the snackbar.
        val depth = with(compose.density) { 6.dp.toPx() }.toInt()
        val shaded = (below + 2 until below + depth).filter { !pixels[x, it].isCloseTo(BACKGROUND) }
        assertTrue(
            "expected the plain background under the snackbar, but ${shaded.size} rows are shaded",
            shaded.isEmpty(),
        )
    }

    private fun Color.isCloseTo(other: Color): Boolean =
        abs(red - other.red) < TOLERANCE &&
            abs(green - other.green) < TOLERANCE &&
            abs(blue - other.blue) < TOLERANCE

    private companion object {
        /** `bg` of the light theme in DESIGN section 1. */
        val BACKGROUND = Color(0xFFF4F5F8)

        /** About 2 steps of 255. */
        const val TOLERANCE = 0.01f
    }
}
