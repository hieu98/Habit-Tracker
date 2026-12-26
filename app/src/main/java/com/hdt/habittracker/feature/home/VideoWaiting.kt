package com.hdt.habittracker.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.ui.KeepDialogWindowLight

/** Screen 33. A window of its own, so that it covers the sheet and takes every tap and back. */
@Composable
internal fun VideoWaiting() {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        KeepDialogWindowLight()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AppTheme.colors.bg),
            verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(Modifier.size(32.dp), color = AppTheme.colors.ink)
            Text(
                text = stringResource(R.string.freeze_video_waiting),
                color = AppTheme.colors.ink2,
                style = AppType.body,
            )
        }
    }
}
