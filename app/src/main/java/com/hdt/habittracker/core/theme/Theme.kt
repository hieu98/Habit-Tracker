package com.hdt.habittracker.core.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

object AppTheme {
    val colors: AppColors
        @Composable @ReadOnlyComposable get() = LocalAppColors.current
}

/** Always light, also on a device in dark mode. */
@Composable
fun HabitTrackerTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppColors provides LightAppColors) {
        MaterialTheme(
            colorScheme = LightMaterialColors,
            shapes = MaterialShapes,
            typography = MaterialTypography,
            content = content,
        )
    }
}
