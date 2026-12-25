package com.hdt.habittracker.feature.habitdetail

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitColors
import com.hdt.habittracker.core.ui.BeadSize
import com.hdt.habittracker.core.ui.DayState
import com.hdt.habittracker.domain.CoveredDay
import com.hdt.habittracker.domain.HabitDetail
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.launch

private const val DAYS_PER_WEEK = 7

/** The most a month can touch. Every month gets this many, so that swiping never moves the card. */
private const val WEEKS_PER_MONTH = 6

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
private val dayFormat = DateTimeFormatter.ofPattern("MMMM d", Locale.US)

/** One page per month, from the month the habit was created in to the current one. */
@Composable
internal fun MonthCalendar(detail: HabitDetail, modifier: Modifier = Modifier) {
    val pageCount = ChronoUnit.MONTHS.between(detail.firstMonth, detail.lastMonth).toInt() + 1
    val pagerState = rememberPagerState(initialPage = pageCount - 1) { pageCount }
    val scope = rememberCoroutineScope()
    // The page it is moving to, so that quick taps on an arrow add up.
    val page = pagerState.targetPage
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(AppTheme.colors.surface, AppShapes.card)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
    ) {
        MonthHeader(
            month = detail.firstMonth.plusMonths(page.toLong()),
            hasPrevious = page > 0,
            hasNext = page < pageCount - 1,
            onPrevious = { scope.launch { pagerState.animateScrollToPage(page - 1) } },
            onNext = { scope.launch { pagerState.animateScrollToPage(page + 1) } },
        )
        WeekdayLetters()
        HorizontalPager(state = pagerState, pageSpacing = Dimens.blockSpacing) { index ->
            MonthGrid(detail, month = detail.firstMonth.plusMonths(index.toLong()))
        }
    }
}

@Composable
private fun MonthHeader(
    month: YearMonth,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MonthArrow(
            icon = R.drawable.ic_chevron_left,
            label = R.string.habit_detail_previous_month,
            enabled = hasPrevious,
            onClick = onPrevious,
        )
        Text(
            text = monthFormat.format(month),
            modifier = Modifier
                .weight(1f)
                .semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            color = AppTheme.colors.ink,
            textAlign = TextAlign.Center,
            style = AppType.title,
        )
        MonthArrow(
            icon = R.drawable.ic_chevron_right,
            label = R.string.habit_detail_next_month,
            enabled = hasNext,
            onClick = onNext,
        )
    }
}

@Composable
private fun MonthArrow(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(Dimens.minTouchTarget),
        enabled = enabled,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = stringResource(label),
            tint = if (enabled) AppTheme.colors.ink else AppTheme.colors.line,
        )
    }
}

/** Starts on Sunday, like the week on Home. */
@Composable
private fun WeekdayLetters() {
    // Every day already reads out its date.
    Row(Modifier.clearAndSetSemantics {}) {
        repeat(DAYS_PER_WEEK) { index ->
            Text(
                text = DayOfWeek.SUNDAY.plus(index.toLong())
                    .getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                modifier = Modifier.weight(1f),
                color = AppTheme.colors.ink2,
                textAlign = TextAlign.Center,
                style = AppType.caption,
            )
        }
    }
}

@Composable
private fun MonthGrid(detail: HabitDetail, month: YearMonth) {
    val firstDay = month.atDay(1)
    // DayOfWeek counts from Monday = 1 to Sunday = 7.
    val gridStart = firstDay.minusDays((firstDay.dayOfWeek.value % DAYS_PER_WEEK).toLong())
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(WEEKS_PER_MONTH) { week ->
            Row {
                repeat(DAYS_PER_WEEK) { weekday ->
                    val date = gridStart.plusDays((week * DAYS_PER_WEEK + weekday).toLong())
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (YearMonth.from(date) == month) {
                            CalendarDay(date, detail.dayState(date), detail.habit.colorIndex)
                        } else {
                            Spacer(Modifier.size(BeadSize))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(date: LocalDate, state: DayState?, colorIndex: Int) {
    val colors = AppTheme.colors
    val dayName = dayFormat.format(date)
    val description = if (state == null) dayName else stringResource(state.description, dayName)
    val day = Modifier
        .size(BeadSize)
        .clearAndSetSemantics { contentDescription = description }
    Box(
        modifier = when (state) {
            DayState.DONE -> day.background(HabitColors[colorIndex], CircleShape)
            DayState.TODAY -> day.border(2.5.dp, colors.ink, CircleShape)
            DayState.FREEZE -> day.background(colors.iceSoft, CircleShape)
            DayState.TRAVEL -> day.background(colors.travelSoft, CircleShape)
            DayState.MISSED -> day.background(colors.surface2, CircleShape)
            else -> day
        },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "${date.dayOfMonth}",
            color = when (state) {
                DayState.DONE -> colors.onBrand
                DayState.TODAY -> colors.ink
                DayState.FREEZE -> colors.onIce
                DayState.TRAVEL -> colors.onTravel
                DayState.MISSED -> colors.ink2
                else -> colors.ink3
            },
            softWrap = false,
            style = AppType.label,
        )
    }
}

/** Null before the habit existed, even on a day that a freeze or travel covered. */
internal fun HabitDetail.dayState(date: LocalDate): DayState? = when {
    date in doneDays -> DayState.DONE
    date == today -> DayState.TODAY
    date > today -> DayState.FUTURE
    date < firstDay -> null
    else -> when (coveredDays[date]) {
        CoveredDay.FREEZE -> DayState.FREEZE
        CoveredDay.TRAVEL -> DayState.TRAVEL
        null -> DayState.MISSED
    }
}
