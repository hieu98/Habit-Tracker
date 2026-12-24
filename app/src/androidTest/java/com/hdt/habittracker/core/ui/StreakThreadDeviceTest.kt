package com.hdt.habittracker.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The day labels are hidden from semantics because the beads read out the day, so this compares
 * what is drawn. Each label must be as wide as its single letter: "Mon" is about twice "M".
 */
@RunWith(AndroidJUnit4::class)
class StreakThreadDeviceTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun dayLabels_fromSunday_areSingleLetters() {
        val letters = listOf("S", "M", "T", "W", "T", "F", "S")
        val sunday = LocalDate.of(2026, 1, 4)
        compose.setContent {
            HabitTrackerTheme(darkTheme = false) {
                val density = Density(LocalDensity.current.density, fontScale = 1f)
                CompositionLocalProvider(LocalDensity provides density) {
                    Column(Modifier.background(AppTheme.colors.bg)) {
                        Box(Modifier.testTag("thread").background(AppTheme.colors.bg)) {
                            StreakThread(
                                days = List(7) {
                                    StreakDay(sunday.plusDays(it.toLong()), DayState.DONE)
                                },
                                today = sunday.plusDays(6),
                            )
                        }
                        Row(
                            Modifier
                                .testTag("letters")
                                .fillMaxWidth()
                                .background(AppTheme.colors.bg),
                        ) {
                            letters.forEach { letter ->
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = letter,
                                        color = AppTheme.colors.ink2,
                                        style = AppType.caption,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val thread = compose.onNodeWithTag("thread")
        val bead = compose.onNodeWithContentDescription("Sunday, done")
        val labelsHeight = with(compose.density) {
            val top = thread.fetchSemanticsNode().boundsInRoot.top
            (bead.fetchSemanticsNode().boundsInRoot.top - top - 4.dp.toPx()).toInt()
        }
        val expected = compose.onNodeWithTag("letters").captureToImage().toPixelMap()
        val expectedWidths = expected.inkWidths(expected.height)
        val actualWidths = thread.captureToImage().toPixelMap().inkWidths(labelsHeight)

        val tolerance = with(compose.density) { 1.5.dp.toPx() }
        letters.forEachIndexed { index, letter ->
            assertTrue("reference $letter was not drawn", expectedWidths[index] > 0)
            assertEquals(
                "width in px of label $index, expected the single letter $letter",
                expectedWidths[index].toFloat(),
                actualWidths[index].toFloat(),
                tolerance,
            )
        }
    }

    /** Width of the dark text in each of the 7 columns, looking only at the top [rows] rows. */
    private fun PixelMap.inkWidths(rows: Int): List<Int> = List(7) { column ->
        val inked = (width * column / 7 until width * (column + 1) / 7).filter { x ->
            (0 until rows).any { y -> this[x, y].luminance() < 0.5f }
        }
        if (inked.isEmpty()) 0 else inked.last() - inked.first() + 1
    }
}
