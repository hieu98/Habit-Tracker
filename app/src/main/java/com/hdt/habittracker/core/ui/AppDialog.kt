package com.hdt.habittracker.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.DialogProperties
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens

/** A question with its answers below each other. [buttons] are [BigButton]s. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    icon: (@Composable () -> Unit)? = null,
    buttons: @Composable ColumnScope.() -> Unit,
) {
    BasicAlertDialog(onDismissRequest = onDismiss, properties = properties) {
        KeepDialogWindowLight()
        Column(
            modifier = Modifier
                .clip(AppShapes.dialog)
                .background(AppTheme.colors.surface)
                .verticalScroll(rememberScrollState())
                .padding(Dimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            icon?.invoke()
            Text(
                text = title,
                modifier = Modifier
                    .padding(bottom = Dimens.rowSpacing)
                    .semantics { heading() },
                color = AppTheme.colors.ink,
                textAlign = TextAlign.Center,
                style = AppType.heading2,
            )
            buttons()
        }
    }
}
