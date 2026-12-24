package com.hdt.habittracker.feature.templates

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.EmojiTile
import com.hdt.habittracker.core.ui.label
import com.hdt.habittracker.domain.Goal
import com.hdt.habittracker.domain.HabitTemplate
import com.hdt.habittracker.domain.templates

@get:StringRes
private val Goal.tabLabel: Int
    get() = when (this) {
        Goal.HEALTH -> R.string.templates_health
        Goal.FOCUS -> R.string.templates_focus
        Goal.SLEEP -> R.string.templates_sleep
        Goal.CALM -> R.string.templates_calm
    }

@Composable
fun TemplatesScreen(
    onWriteOwn: () -> Unit,
    onSelect: (HabitTemplate) -> Unit,
    onClose: () -> Unit,
) {
    var goal by rememberSaveable { mutableStateOf(Goal.HEALTH) }
    BackHandler(onBack = onClose)

    Scaffold { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TopBar(onClose)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.screenPadding, vertical = Dimens.blockSpacing),
                verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing),
            ) {
                WriteOwnRow(onWriteOwn)
                GoalTabs(selected = goal, onSelect = { goal = it })
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing)) {
                    goal.templates.forEach { template ->
                        TemplateRow(template, onClick = { onSelect(template) })
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(onClose: () -> Unit) {
    Row(
        // The cross lines up with the content below: its touch target is 12 dp wider on each side.
        modifier = Modifier.padding(start = Dimens.screenPadding - 12.dp, end = Dimens.screenPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(Dimens.minTouchTarget)) {
            Icon(
                painter = painterResource(R.drawable.ic_x),
                contentDescription = stringResource(R.string.templates_close),
                tint = AppTheme.colors.ink,
            )
        }
        Text(
            text = stringResource(R.string.templates_title),
            modifier = Modifier.semantics { heading() },
            color = AppTheme.colors.ink,
            style = AppType.title,
        )
    }
}

@Composable
private fun WriteOwnRow(onClick: () -> Unit) {
    IdeaRow(
        text = stringResource(R.string.templates_write_own),
        onClick = onClick,
        modifier = Modifier.border(2.dp, AppTheme.colors.ink, AppShapes.card),
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { RowIcon(R.drawable.ic_pencil) }
    }
}

@Composable
private fun TemplateRow(template: HabitTemplate, onClick: () -> Unit) {
    IdeaRow(
        text = stringResource(template.label),
        onClick = onClick,
        trailing = {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { RowIcon(R.drawable.ic_plus) }
        },
    ) {
        EmojiTile(emoji = template.emoji, colorIndex = template.colorIndex)
    }
}

@Composable
private fun IdeaRow(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
    leading: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(AppTheme.colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            color = AppTheme.colors.ink,
            style = AppType.title,
        )
        trailing()
    }
}

@Composable
private fun RowIcon(@DrawableRes icon: Int) {
    Icon(
        painter = painterResource(icon),
        contentDescription = null,
        modifier = Modifier.size(Dimens.icon),
        tint = AppTheme.colors.ink,
    )
}

/** Wraps to a second line when a large font does not leave room for all four. */
@Composable
private fun GoalTabs(selected: Goal, onSelect: (Goal) -> Unit) {
    val colors = AppTheme.colors
    FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
    ) {
        Goal.entries.forEach { goal ->
            val isSelected = goal == selected
            Surface(
                selected = isSelected,
                onClick = { onSelect(goal) },
                modifier = Modifier.semantics { role = Role.Tab },
                shape = AppShapes.card,
                color = if (isSelected) colors.cta else colors.surface,
                contentColor = if (isSelected) colors.onCta else colors.ink,
                border = if (isSelected) null else BorderStroke(1.5.dp, colors.line),
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = stringResource(goal.tabLabel), style = AppType.label)
                }
            }
        }
    }
}

@AppPreviews
@Composable
private fun TemplatesPreview() {
    HabitTrackerTheme {
        TemplatesScreen(onWriteOwn = {}, onSelect = {}, onClose = {})
    }
}
