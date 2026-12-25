package com.hdt.habittracker.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.ui.AppBottomSheet
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.BigButton
import com.hdt.habittracker.core.ui.EmojiTile
import com.hdt.habittracker.core.ui.PreviewStates
import com.hdt.habittracker.core.ui.StreakThread
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.Home
import com.hdt.habittracker.domain.HomeGroup
import com.hdt.habittracker.domain.HomeHabit
import com.hdt.habittracker.domain.TimeOfDay
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AllDoneSheet(home: Home, onClose: () -> Unit) {
    AppBottomSheet(onDismiss = onClose) { AllDone(home, onClose) }
}

// ponytail: no `Share my streak` yet, task 17 adds the screen it opens.
@Composable
private fun AllDone(home: Home, onClose: () -> Unit) {
    val colors = AppTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(
                start = Dimens.screenPadding,
                end = Dimens.screenPadding,
                bottom = Dimens.screenPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(
                Dimens.rowSpacing,
                Alignment.CenterHorizontally,
            ),
            verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
        ) {
            home.groups.flatMap { it.habits }.forEach { (habit) ->
                EmojiTile(emoji = habit.emoji, colorIndex = habit.colorIndex)
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (home.totalCount == 1) {
                    stringResource(R.string.all_done_title_one)
                } else {
                    stringResource(R.string.all_done_title_other, home.totalCount)
                },
                modifier = Modifier.semantics { heading() },
                color = colors.ink,
                textAlign = TextAlign.Center,
                style = AppType.heading2,
            )
            Text(
                text = if (home.streak == 1) {
                    stringResource(R.string.all_done_text_one)
                } else {
                    stringResource(R.string.all_done_text_other, home.streak)
                },
                color = colors.ink2,
                textAlign = TextAlign.Center,
                style = AppType.body,
            )
        }
        StreakThread(days = home.week(), today = home.date)
        BigButton(text = stringResource(R.string.all_done_close), onClick = onClose)
    }
}

@AppPreviews
@Composable
private fun AllDonePreview() {
    val today = LocalDate.of(2027, 1, 6)
    val habits = listOf("💧", "🤸", "📖", "📝").mapIndexed { index, emoji ->
        HomeHabit(
            habit = Habit(
                id = index.toLong(),
                name = "",
                emoji = emoji,
                colorIndex = index,
                timeOfDay = TimeOfDay.ANYTIME,
                sortOrder = index,
                createdDate = today,
            ),
            streak = 12,
            isDone = true,
        )
    }
    PreviewStates {
        AllDone(
            home = Home(
                date = today,
                groups = listOf(HomeGroup(TimeOfDay.ANYTIME, habits)),
                streak = 12,
                doneDays = List(4) { today.minusDays(it.toLong()) }.toSet(),
            ),
            onClose = {},
        )
    }
}
