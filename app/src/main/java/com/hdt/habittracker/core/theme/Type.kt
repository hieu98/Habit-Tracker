package com.hdt.habittracker.core.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hdt.habittracker.R

private val Figtree = FontFamily(
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
    Font(R.font.figtree_extrabold, FontWeight.ExtraBold),
    Font(R.font.figtree_black, FontWeight.Black),
)

/** Text styles of section 2 in docs/DESIGN.md. */
object AppType {
    val numberHero = figtree(FontWeight.Black, size = 96, lineHeight = 92)
    val numberLarge = figtree(FontWeight.Black, size = 40, lineHeight = 44)
    val heading1 = figtree(FontWeight.ExtraBold, size = 28, lineHeight = 34)
    val heading2 = figtree(FontWeight.ExtraBold, size = 22, lineHeight = 28)
    val title = figtree(FontWeight.Bold, size = 17, lineHeight = 22)
    val body = figtree(FontWeight.Medium, size = 15, lineHeight = 22)
    val label = figtree(FontWeight.SemiBold, size = 13, lineHeight = 18)
    val caption = figtree(FontWeight.SemiBold, size = 12, lineHeight = 16)
}

private fun figtree(weight: FontWeight, size: Int, lineHeight: Int) = TextStyle(
    fontFamily = Figtree,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
)

// displayLarge is not numberHero: the Material time picker uses it inside an 80 dp tall box.
internal val MaterialTypography = Typography(
    displayLarge = AppType.numberLarge,
    displayMedium = AppType.numberLarge,
    displaySmall = AppType.numberLarge,
    headlineLarge = AppType.heading1,
    headlineMedium = AppType.heading1,
    headlineSmall = AppType.heading2,
    titleLarge = AppType.heading2,
    titleMedium = AppType.title,
    titleSmall = AppType.label,
    bodyLarge = AppType.body,
    bodyMedium = AppType.body,
    bodySmall = AppType.label,
    labelLarge = AppType.title,
    labelMedium = AppType.label,
    labelSmall = AppType.caption,
)
