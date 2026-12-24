package com.hdt.habittracker.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.Dimens

/** [habitName] is what a screen reader says, followed by the checked state. */
@Composable
fun CheckButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    habitName: String,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val look = if (checked) {
        Modifier.background(colors.brand)
    } else {
        Modifier
            .background(colors.surface)
            .border(2.dp, colors.line, AppShapes.control)
    }
    Box(
        modifier = modifier
            .size(Dimens.minTouchTarget)
            .clip(AppShapes.control)
            .then(look)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .semantics { contentDescription = habitName },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            modifier = Modifier.size(Dimens.icon),
            tint = if (checked) colors.onBrand else colors.ink3,
        )
    }
}

@AppPreviews
@Composable
private fun CheckButtonPreview() {
    PreviewStates {
        CheckButton(checked = false, onCheckedChange = {}, habitName = "Read 2 pages")
        CheckButton(checked = true, onCheckedChange = {}, habitName = "Read 2 pages")
    }
}
