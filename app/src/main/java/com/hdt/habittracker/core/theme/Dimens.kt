package com.hdt.habittracker.core.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** Sizes of section 3 in docs/DESIGN.md. The 2.25 icon stroke is in the `ic_*` drawables. */
object Dimens {
    val screenPadding = 20.dp
    val blockSpacing = 16.dp
    val rowSpacing = 8.dp
    val minTouchTarget = 48.dp
    val icon = 24.dp
}

object AppShapes {
    /** Check button and emoji tile. */
    val control = RoundedCornerShape(16.dp)
    val card = RoundedCornerShape(20.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val dialog = RoundedCornerShape(28.dp)
}

/** The add button is the only element with a shadow. */
val AddButtonShadow = Shadow(
    radius = 16.dp,
    color = Color.Black.copy(alpha = 0.25f),
    offset = DpOffset(x = 0.dp, y = 6.dp),
)

internal val MaterialShapes = Shapes(
    medium = AppShapes.control,
    large = AppShapes.card,
    extraLarge = AppShapes.dialog,
)
