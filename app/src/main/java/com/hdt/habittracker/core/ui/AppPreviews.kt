package com.hdt.habittracker.core.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitTrackerTheme

private const val DESIGN_FRAME = "spec:width=360dp,height=800dp"

@Preview(name = "Light", device = DESIGN_FRAME)
@Preview(name = "Dark", device = DESIGN_FRAME, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", device = DESIGN_FRAME, fontScale = 1.5f)
annotation class AppPreviews

/** Stacks the states of one component on the screen background. For previews only. */
@Composable
internal fun PreviewStates(content: @Composable ColumnScope.() -> Unit) {
    HabitTrackerTheme {
        Column(
            modifier = Modifier
                .background(AppTheme.colors.bg)
                .padding(Dimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing),
            content = content,
        )
    }
}
