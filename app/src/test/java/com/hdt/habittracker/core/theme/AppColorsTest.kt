package com.hdt.habittracker.core.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class AppColorsTest {

    @Test
    fun `emoji tile is an opaque mix of the habit color and the card`() {
        // 24% of 5B8DEF on FFFFFF and 34% of it on 1B1D31.
        assertRgb(expected = 0xD8E4FB, LightAppColors.emojiTile(colorIndex = 0))
        assertRgb(expected = 0x314372, DarkAppColors.emojiTile(colorIndex = 0))
    }

    @Test
    fun `there are 8 habit colors`() {
        assertEquals(8, HabitColors.distinct().size)
    }

    private fun assertRgb(expected: Int, actual: Color) {
        assertEquals(1f, actual.alpha)
        val channels = listOf(actual.red, actual.green, actual.blue)
        listOf(16, 8, 0).zip(channels).forEach { (shift, channel) ->
            assertEquals(((expected shr shift) and 0xFF) / 255f, channel, 1.5f / 255f)
        }
    }
}
