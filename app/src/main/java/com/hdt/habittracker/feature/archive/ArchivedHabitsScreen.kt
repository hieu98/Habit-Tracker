package com.hdt.habittracker.feature.archive

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.EmojiTile
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.TimeOfDay
import java.time.LocalDate
import org.koin.androidx.compose.koinViewModel

@Composable
fun ArchivedHabitsScreen(onBack: () -> Unit) {
    val viewModel: ArchivedHabitsViewModel = koinViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(onBack = onBack)
    ArchivedHabitsContent(uiState = uiState, onRestore = viewModel::onRestore, onBack = onBack)
}

@Composable
private fun ArchivedHabitsContent(
    uiState: ArchivedHabitsUiState,
    onRestore: (Long) -> Unit,
    onBack: () -> Unit,
) {
    Scaffold { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TopBar(onBack)
            when (uiState) {
                ArchivedHabitsUiState.Loading -> Unit
                is ArchivedHabitsUiState.Content -> if (uiState.habits.isEmpty()) {
                    EmptyArchive()
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = Dimens.screenPadding,
                            vertical = Dimens.blockSpacing,
                        ),
                        verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
                    ) {
                        items(items = uiState.habits, key = { it.id }) { habit ->
                            ArchivedRow(habit, onRestore = { onRestore(habit.id) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(onBack: () -> Unit) {
    Row(
        // The arrow lines up with the content below: its touch target is 12 dp wider on each side.
        modifier = Modifier.padding(start = Dimens.screenPadding - 12.dp, end = Dimens.screenPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(Dimens.minTouchTarget)) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_left),
                contentDescription = stringResource(R.string.archive_back),
                tint = AppTheme.colors.ink,
            )
        }
        Text(
            text = stringResource(R.string.archive_title),
            modifier = Modifier.semantics { heading() },
            color = AppTheme.colors.ink,
            style = AppType.title,
        )
    }
}

@Composable
private fun ArchivedRow(habit: Habit, onRestore: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppTheme.colors.surface, AppShapes.card)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EmojiTile(emoji = habit.emoji, colorIndex = habit.colorIndex)
        Text(
            text = habit.name,
            modifier = Modifier.weight(1f),
            color = AppTheme.colors.ink,
            overflow = TextOverflow.Ellipsis,
            maxLines = 2,
            style = AppType.title,
        )
        RestoreButton(habitName = habit.name, onClick = onRestore)
    }
}

/** The chip of section 4 in docs/DESIGN.md. */
@Composable
private fun RestoreButton(habitName: String, onClick: () -> Unit) {
    // Without the name, a screen reader says the same for every row.
    val description = stringResource(R.string.archive_restore_habit, habitName)
    Surface(
        onClick = onClick,
        modifier = Modifier.semantics {
            role = Role.Button
            contentDescription = description
        },
        shape = AppShapes.card,
        color = AppTheme.colors.surface,
        contentColor = AppTheme.colors.ink,
        border = BorderStroke(1.5.dp, AppTheme.colors.line),
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 40.dp)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = stringResource(R.string.archive_restore), style = AppType.label)
        }
    }
}

@Composable
private fun EmptyArchive() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_archive),
            contentDescription = null,
            modifier = Modifier
                .padding(bottom = Dimens.rowSpacing)
                .size(48.dp),
            tint = AppTheme.colors.ink3,
        )
        Text(
            text = stringResource(R.string.archive_empty_title),
            color = AppTheme.colors.ink,
            textAlign = TextAlign.Center,
            style = AppType.heading2,
        )
        Text(
            text = stringResource(R.string.archive_empty_text),
            color = AppTheme.colors.ink2,
            textAlign = TextAlign.Center,
            style = AppType.body,
        )
    }
}

@AppPreviews
@Composable
private fun ArchivedHabitsPreview() {
    val habit = Habit(
        id = 1,
        name = "Read 2 pages",
        emoji = "📖",
        colorIndex = 4,
        timeOfDay = TimeOfDay.EVENING,
        sortOrder = 0,
        createdDate = LocalDate.of(2027, 1, 1),
    )
    val habits = listOf(
        habit,
        habit.copy(id = 2, name = "Phone away for 10 minutes now", emoji = "📵", colorIndex = 5),
    )
    HabitTrackerTheme {
        ArchivedHabitsContent(ArchivedHabitsUiState.Content(habits), onRestore = {}, onBack = {})
    }
}

@AppPreviews
@Composable
private fun EmptyArchivePreview() {
    HabitTrackerTheme {
        ArchivedHabitsContent(ArchivedHabitsUiState.Content(emptyList()), onRestore = {}, onBack = {})
    }
}
