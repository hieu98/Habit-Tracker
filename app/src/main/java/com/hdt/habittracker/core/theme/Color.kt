package com.hdt.habittracker.core.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/** Color roles of section 1 in docs/DESIGN.md. */
@Immutable
data class AppColors(
    val brand: Color,
    val onBrand: Color,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val line: Color,
    val cta: Color,
    val onCta: Color,
    val ice: Color,
    val iceSoft: Color,
    val onIce: Color,
    val travel: Color,
    val travelSoft: Color,
    val onTravel: Color,
    val danger: Color,
    private val emojiTileMix: Float,
) {
    /** Opaque background of an emoji tile. [colorIndex] is `Habit.colorIndex`. */
    fun emojiTile(colorIndex: Int): Color =
        HabitColors[colorIndex].copy(alpha = emojiTileMix).compositeOver(surface)
}

/** In the order of `Habit.colorIndex`. Same in light and dark. Content on top uses `onBrand`. */
val HabitColors: List<Color> = listOf(
    Color(0xFF5B8DEF), // blue
    Color(0xFF2FB7C4), // teal
    Color(0xFF3DBE8B), // green
    Color(0xFF9CCB3B), // lime
    Color(0xFFFF9F45), // orange
    Color(0xFFFF7A66), // coral
    Color(0xFFF277B0), // pink
    Color(0xFF9A7BF2), // violet
)

internal val LightAppColors = AppColors(
    brand = Color(0xFFFFCF33),
    onBrand = Color(0xFF15172B),
    bg = Color(0xFFF4F5F8),
    surface = Color(0xFFFFFFFF),
    surface2 = Color(0xFFE9EBF1),
    ink = Color(0xFF15172B),
    ink2 = Color(0xFF4F536B),
    ink3 = Color(0xFF6A6E85),
    line = Color(0xFFDDE0E8),
    cta = Color(0xFF15172B),
    onCta = Color(0xFFFFFFFF),
    ice = Color(0xFF6EC8F2),
    iceSoft = Color(0xFFDDF2FC),
    onIce = Color(0xFF0B4A68),
    travel = Color(0xFF8E7CF0),
    travelSoft = Color(0xFFE8E4FD),
    onTravel = Color(0xFF3D2E9E),
    danger = Color(0xFFB3261E),
    emojiTileMix = 0.24f,
)

internal val DarkAppColors = AppColors(
    brand = Color(0xFFFFCF33),
    onBrand = Color(0xFF15172B),
    bg = Color(0xFF101120),
    surface = Color(0xFF1B1D31),
    surface2 = Color(0xFF282B43),
    ink = Color(0xFFF5F6FB),
    ink2 = Color(0xFFB3B7CC),
    ink3 = Color(0xFF9095AE),
    line = Color(0xFF30344E),
    cta = Color(0xFFFFCF33),
    onCta = Color(0xFF15172B),
    ice = Color(0xFF6EC8F2),
    iceSoft = Color(0xFF17384A),
    onIce = Color(0xFFBDE8FC),
    travel = Color(0xFF8E7CF0),
    travelSoft = Color(0xFF2E2A55),
    onTravel = Color(0xFFD3CBFF),
    danger = Color(0xFFFF8A80),
    emojiTileMix = 0.34f,
)

internal val LocalAppColors = staticCompositionLocalOf<AppColors> {
    error("Wrap the content in HabitTrackerTheme")
}

internal val LightMaterialColors = LightAppColors.applyTo(
    base = lightColorScheme(),
    inversePrimary = DarkAppColors.cta,
)

internal val DarkMaterialColors = DarkAppColors.applyTo(
    base = darkColorScheme(),
    inversePrimary = LightAppColors.cta,
)

/** Keeps stock Material components (dialogs, sheets, time picker, snackbar) on the app palette. */
private fun AppColors.applyTo(base: ColorScheme, inversePrimary: Color): ColorScheme = base.copy(
    primary = cta,
    onPrimary = onCta,
    primaryContainer = brand,
    onPrimaryContainer = onBrand,
    inversePrimary = inversePrimary,
    secondary = ink2,
    onSecondary = surface,
    secondaryContainer = surface2,
    onSecondaryContainer = ink,
    tertiary = travel,
    onTertiary = onBrand,
    tertiaryContainer = brand,
    onTertiaryContainer = onBrand,
    background = bg,
    onBackground = ink,
    surface = surface,
    onSurface = ink,
    surfaceVariant = surface2,
    onSurfaceVariant = ink2,
    surfaceTint = surface,
    inverseSurface = ink,
    inverseOnSurface = bg,
    error = danger,
    onError = surface,
    // Must differ from surface: Material looks up content colors by background color and tries
    // errorContainer first, which would turn the content of every dialog and sheet red.
    errorContainer = danger,
    onErrorContainer = surface,
    outline = line,
    outlineVariant = line,
    surfaceBright = surface,
    surfaceDim = bg,
    surfaceContainerLowest = surface,
    surfaceContainerLow = surface,
    surfaceContainer = surface,
    surfaceContainerHigh = surface,
    surfaceContainerHighest = surface2,
)
