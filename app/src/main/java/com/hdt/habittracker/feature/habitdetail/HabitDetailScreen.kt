package com.hdt.habittracker.feature.habitdetail

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.core.ui.AppBottomSheet
import com.hdt.habittracker.core.ui.AppDialog
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.BigButton
import com.hdt.habittracker.core.ui.BigButtonStyle
import com.hdt.habittracker.core.ui.EmojiTile
import com.hdt.habittracker.core.ui.format
import com.hdt.habittracker.core.ui.label
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitDetail
import com.hdt.habittracker.domain.TimeOfDay
import java.time.LocalDate
import java.time.LocalTime
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun HabitDetailScreen(
    habitId: Long,
    onEdit: () -> Unit,
    onRemoved: (HabitRemoval) -> Unit,
    onBack: () -> Unit,
) {
    val viewModel: HabitDetailViewModel = koinViewModel { parametersOf(habitId) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnRemoved by rememberUpdatedState(onRemoved)
    LaunchedEffect(viewModel) {
        viewModel.removed.collect { currentOnRemoved(it) }
    }
    BackHandler(onBack = onBack)
    HabitDetailContent(
        uiState = uiState,
        onEdit = onEdit,
        onArchive = viewModel::onArchive,
        onDelete = viewModel::onDelete,
        onBack = onBack,
    )
}

@Composable
internal fun HabitDetailContent(
    uiState: HabitDetailUiState,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    var showMenu by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    Scaffold { innerPadding ->
        if (uiState is HabitDetailUiState.Content) {
            val detail = uiState.detail
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                TopBar(onBack = onBack, onEdit = onEdit, onMore = { showMenu = true })
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Dimens.screenPadding, vertical = Dimens.blockSpacing),
                    verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing),
                ) {
                    HabitHeader(detail.habit)
                    Stats(detail)
                    MonthCalendar(detail)
                }
            }
            if (showMenu) {
                MenuSheet(
                    habitName = detail.habit.name,
                    onEdit = {
                        // Or the menu would be open again after the form.
                        showMenu = false
                        onEdit()
                    },
                    onArchive = onArchive,
                    onDelete = {
                        showMenu = false
                        showDeleteDialog = true
                    },
                    onDismiss = { showMenu = false },
                )
            }
            if (showDeleteDialog) {
                DeleteDialog(
                    onDelete = onDelete,
                    onArchive = onArchive,
                    onDismiss = { showDeleteDialog = false },
                )
            }
        }
    }
}

@Composable
private fun TopBar(onBack: () -> Unit, onEdit: () -> Unit, onMore: () -> Unit) {
    // The icons line up with the content below: a touch target is 12 dp wider on each side.
    Row(Modifier.padding(horizontal = Dimens.screenPadding - 12.dp)) {
        BarButton(R.drawable.ic_arrow_left, R.string.habit_detail_back, onBack)
        Spacer(Modifier.weight(1f))
        BarButton(R.drawable.ic_pencil, R.string.habit_detail_edit, onEdit)
        BarButton(R.drawable.ic_more_vertical, R.string.habit_detail_more, onMore)
    }
}

@Composable
private fun BarButton(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(Dimens.minTouchTarget)) {
        Icon(
            painter = painterResource(icon),
            contentDescription = stringResource(label),
            tint = AppTheme.colors.ink,
        )
    }
}

@Composable
private fun HabitHeader(habit: Habit) {
    val timeOfDay = stringResource(habit.timeOfDay.label)
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EmojiTile(emoji = habit.emoji, colorIndex = habit.colorIndex, size = 64.dp)
        Column(Modifier.weight(1f)) {
            Text(
                text = habit.name,
                modifier = Modifier.semantics { heading() },
                color = AppTheme.colors.ink,
                style = AppType.heading2,
            )
            Text(
                text = habit.reminderTime?.let {
                    stringResource(R.string.habit_detail_time, timeOfDay, it.format(is24Hour))
                } ?: timeOfDay,
                color = AppTheme.colors.ink2,
                style = AppType.label,
            )
        }
    }
}

@Composable
private fun Stats(detail: HabitDetail) {
    Row(
        modifier = Modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
    ) {
        val tile = Modifier
            .weight(1f)
            .fillMaxHeight()
        StatTile("${detail.streak}", R.string.habit_detail_streak, tile)
        StatTile("${detail.bestStreak}", R.string.habit_detail_best_streak, tile)
        StatTile(
            value = detail.completionPercent
                ?.let { stringResource(R.string.habit_detail_rate_value, it) }
                ?: stringResource(R.string.habit_detail_rate_none),
            label = R.string.habit_detail_rate,
            modifier = tile,
        )
    }
}

@Composable
private fun StatTile(value: String, @StringRes label: Int, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(AppTheme.colors.surface, AppShapes.card)
            .padding(horizontal = 12.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) {},
        // Keeps the labels in line when one number had to shrink.
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = value,
            color = AppTheme.colors.ink,
            // A tile is too narrow for "100%" in full size.
            autoSize = TextAutoSize.StepBased(
                minFontSize = 12.sp,
                maxFontSize = AppType.numberLarge.fontSize,
            ),
            maxLines = 1,
            style = AppType.numberLarge,
        )
        Text(text = stringResource(label), color = AppTheme.colors.ink2, style = AppType.caption)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MenuSheet(
    habitName: String,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppBottomSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = Dimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
        ) {
            Text(
                text = habitName,
                modifier = Modifier
                    .padding(horizontal = Dimens.screenPadding)
                    .semantics { heading() },
                color = AppTheme.colors.ink,
                style = AppType.heading2,
            )
            val ink = AppTheme.colors.ink
            MenuRow(R.drawable.ic_pencil, R.string.habit_detail_edit, ink, onEdit)
            MenuRow(R.drawable.ic_archive, R.string.habit_detail_archive, ink, onArchive)
            MenuRow(
                icon = R.drawable.ic_trash,
                label = R.string.habit_detail_delete,
                color = AppTheme.colors.danger,
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun DeleteDialog(onDelete: () -> Unit, onArchive: () -> Unit, onDismiss: () -> Unit) {
    AppDialog(title = stringResource(R.string.delete_title), onDismiss = onDismiss) {
        BigButton(
            text = stringResource(R.string.delete_confirm),
            onClick = onDelete,
            style = BigButtonStyle.DANGER,
        )
        BigButton(text = stringResource(R.string.delete_archive), onClick = onArchive)
        BigButton(
            text = stringResource(R.string.delete_cancel),
            onClick = onDismiss,
            style = BigButtonStyle.TEXT,
        )
    }
}

@Composable
private fun MenuRow(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    color: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = Dimens.screenPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(Dimens.icon),
            tint = color,
        )
        Text(text = stringResource(label), color = color, style = AppType.title)
    }
}

@AppPreviews
@Composable
private fun DeleteDialogPreview() {
    HabitTrackerTheme { DeleteDialog(onDelete = {}, onArchive = {}, onDismiss = {}) }
}

@AppPreviews
@Composable
private fun HabitDetailPreview() {
    val today = LocalDate.of(2027, 1, 20)
    HabitTrackerTheme {
        HabitDetailContent(
            uiState = HabitDetailUiState.Content(
                HabitDetail(
                    habit = Habit(
                        id = 1,
                        name = "Read 2 pages",
                        emoji = "📖",
                        colorIndex = 4,
                        timeOfDay = TimeOfDay.EVENING,
                        reminderTime = LocalTime.of(21, 30),
                        sortOrder = 0,
                        createdDate = today.minusDays(40),
                    ),
                    today = today,
                    streak = 12,
                    bestStreak = 128,
                    doneDays = (1L..40L).filter { it != 13L }.map { today.minusDays(it) }.toSet(),
                ),
            ),
            onEdit = {},
            onArchive = {},
            onDelete = {},
            onBack = {},
        )
    }
}
