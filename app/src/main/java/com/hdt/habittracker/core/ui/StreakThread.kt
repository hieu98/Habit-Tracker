package com.hdt.habittracker.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.core.theme.AppColors
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Larger day labels no longer fit 7 columns inside a card on a 360 dp wide screen. */
private const val MAX_LABEL_SCALE = 1.5f

data class StreakDay(val date: LocalDate, val state: DayState)

/** [days] are the 7 consecutive days to show, oldest first. */
@Composable
fun StreakThread(days: List<StreakDay>, today: LocalDate, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val density = LocalDensity.current
    val labelDensity = Density(density.density, density.fontScale.coerceAtMost(MAX_LABEL_SCALE))
    Row(modifier.fillMaxWidth()) {
        days.forEachIndexed { index, day ->
            val previous = days.getOrNull(index - 1)
            val next = days.getOrNull(index + 1)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CompositionLocalProvider(LocalDensity provides labelDensity) {
                    Text(
                        text = day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                        // The bead already reads out the full day name.
                        modifier = Modifier.clearAndSetSemantics {},
                        color = if (day.date == today) colors.ink else colors.ink2,
                        softWrap = false,
                        style = AppType.caption,
                    )
                }
                Box(contentAlignment = Alignment.Center) {
                    Row(Modifier.fillMaxWidth()) {
                        HalfLink(previous?.let { colors.link(it.state, day.state) })
                        HalfLink(next?.let { colors.link(day.state, it.state) })
                    }
                    DayBead(state = day.state, dayOfWeek = day.date.dayOfWeek)
                }
            }
        }
    }
}

/** The part of a link inside one day's column. Null at both ends of the thread. */
@Composable
private fun RowScope.HalfLink(color: Color?) {
    val half = Modifier
        .weight(1f)
        .height(5.dp)
    Spacer(if (color == null) half else half.background(color))
}

/** Color of the link between two neighboring days, [left] being the earlier one. */
internal fun AppColors.link(left: DayState, right: DayState): Color {
    if (beadColor(left) == null) return surface2
    return beadColor(right) ?: surface2
}

private fun AppColors.beadColor(state: DayState): Color? = when (state) {
    DayState.DONE -> brand
    DayState.FREEZE -> ice
    DayState.TRAVEL -> travel
    DayState.TODAY, DayState.MISSED, DayState.FUTURE, DayState.NOT_STARTED -> null
}

@AppPreviews
@Composable
private fun StreakThreadPreview() {
    PreviewStates {
        previewWeeks.forEach { (todayIndex, states) ->
            StreakThread(
                days = states.mapIndexed { index, state ->
                    StreakDay(previewMonday.plusDays(index.toLong()), state)
                },
                today = previewMonday.plusDays(todayIndex.toLong()),
            )
        }
    }
}

private val previewMonday = LocalDate.of(2026, 1, 5)

/** Index of today to the states of that week. */
private val previewWeeks = listOf(
    4 to listOf(
        DayState.DONE,
        DayState.FREEZE,
        DayState.DONE,
        DayState.TRAVEL,
        DayState.TODAY,
        DayState.FUTURE,
        DayState.FUTURE,
    ),
    3 to listOf(
        DayState.DONE,
        DayState.MISSED,
        DayState.MISSED,
        DayState.DONE,
        DayState.FUTURE,
        DayState.FUTURE,
        DayState.FUTURE,
    ),
    6 to List(7) { DayState.DONE },
)
