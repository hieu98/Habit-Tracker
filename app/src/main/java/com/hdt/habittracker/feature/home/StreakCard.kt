package com.hdt.habittracker.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.ui.AppBottomSheet
import com.hdt.habittracker.core.ui.BigButton
import com.hdt.habittracker.core.ui.BigButtonStyle
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.DayState
import com.hdt.habittracker.core.ui.PreviewStates
import com.hdt.habittracker.core.ui.StreakDay
import com.hdt.habittracker.core.ui.StreakThread
import com.hdt.habittracker.domain.CoveredDay
import com.hdt.habittracker.domain.Home
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@Composable
internal fun StreakCard(home: Home, onFreezesClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface, AppShapes.card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing),
    ) {
        // With a large font the chip moves below the number instead of squeezing it.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(text = "${home.streak}", color = colors.ink, style = AppType.numberLarge)
                Text(
                    text = stringResource(R.string.home_day_streak),
                    color = colors.ink2,
                    style = AppType.label,
                )
            }
            FreezeChip(count = home.freezes, onClick = onFreezesClick)
        }
        StreakThread(days = home.week(), today = home.date)
    }
}

@Composable
private fun FreezeChip(count: Int, onClick: () -> Unit) {
    val clickLabel = stringResource(R.string.freeze_info_open)
    Surface(
        onClick = onClick,
        modifier = Modifier.semantics {
            role = Role.Button
            onClick(label = clickLabel, action = null)
        },
        shape = AppShapes.card,
        color = AppTheme.colors.iceSoft,
        contentColor = AppTheme.colors.onIce,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 40.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_snowflake),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = freezeCount(count),
                style = AppType.label,
            )
        }
    }
}

@Composable
internal fun freezeCount(count: Int): String = if (count == 1) {
    stringResource(R.string.home_freeze_one)
} else {
    stringResource(R.string.home_freeze_other, count)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FreezeSheet(onDismiss: () -> Unit, onSkipVideos: (() -> Unit)? = null) {
    AppBottomSheet(onDismiss = onDismiss) { FreezeInfo(onSkipVideos) }
}

/** [onSkipVideos] is null when there is no Plus to sell. */
@Composable
private fun FreezeInfo(onSkipVideos: (() -> Unit)? = null) {
    val colors = AppTheme.colors
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(
                start = Dimens.screenPadding,
                end = Dimens.screenPadding,
                bottom = Dimens.screenPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing),
    ) {
        Text(
            text = stringResource(R.string.freeze_info_title),
            modifier = Modifier.semantics { heading() },
            color = colors.ink,
            style = AppType.heading2,
        )
        listOf(
            R.string.freeze_info_use,
            R.string.freeze_info_earn,
            R.string.freeze_info_not_enough,
        ).forEach { text ->
            Text(text = stringResource(text), color = colors.ink2, style = AppType.body)
        }
        if (onSkipVideos != null) {
            BigButton(
                text = stringResource(R.string.freeze_info_skip_videos),
                onClick = onSkipVideos,
                style = BigButtonStyle.TEXT,
            )
        }
    }
}

/** The calendar week around [Home.date]. Starts on Sunday, as calendars in the US do. */
internal fun Home.week(): List<StreakDay> {
    val sunday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    return List(7) { index ->
        val day = sunday.plusDays(index.toLong())
        StreakDay(day, dayState(day))
    }
}

/**
 * After a flight west, days from today on can already be done or covered. A check-in still shows,
 * but a covered day does not: the user can still check in on it.
 */
private fun Home.dayState(day: LocalDate): DayState = when {
    day in doneDays -> DayState.DONE
    day == date -> DayState.TODAY
    day > date -> DayState.FUTURE
    firstDay != null && day < firstDay -> DayState.NOT_STARTED
    else -> when (coveredDays[day]) {
        CoveredDay.FREEZE -> DayState.FREEZE
        CoveredDay.TRAVEL -> DayState.TRAVEL
        null -> DayState.MISSED
    }
}

@AppPreviews
@Composable
private fun StreakCardPreview() {
    val today = LocalDate.of(2027, 1, 7)
    PreviewStates {
        StreakCard(
            home = Home(
                date = today,
                groups = emptyList(),
                streak = 128,
                freezes = 2,
                doneDays = setOf(today.minusDays(4), today.minusDays(1)),
                coveredDays = mapOf(
                    today.minusDays(3) to CoveredDay.FREEZE,
                    today.minusDays(2) to CoveredDay.TRAVEL,
                ),
            ),
            onFreezesClick = {},
        )
        StreakCard(
            home = Home(date = today, groups = emptyList(), freezes = 1),
            onFreezesClick = {},
        )
    }
}

@AppPreviews
@Composable
private fun FreezeInfoPreview() {
    PreviewStates { FreezeInfo() }
}
