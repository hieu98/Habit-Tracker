package com.hdt.habittracker.core.ui

import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hdt.habittracker.core.theme.AppTheme

/** The switch of section 4 in docs/DESIGN.md. Without [onCheckedChange] the row around it reacts. */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onBrand,
            checkedTrackColor = colors.brand,
            uncheckedThumbColor = colors.surface,
            uncheckedTrackColor = colors.line,
            uncheckedBorderColor = colors.line,
        ),
    )
}
