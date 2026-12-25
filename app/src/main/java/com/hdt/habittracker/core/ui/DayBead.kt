package com.hdt.habittracker.core.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppTheme
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

internal val BeadSize = 36.dp

enum class DayState(@param:StringRes internal val description: Int) {
    DONE(R.string.day_done),

    /** Today, without a check-in yet. Once checked in, today is [DONE]. */
    TODAY(R.string.day_today),
    FREEZE(R.string.day_freeze),
    TRAVEL(R.string.day_travel),
    MISSED(R.string.day_missed),
    FUTURE(R.string.day_future),

    /** Before the user's first day. Looks like [FUTURE]. */
    NOT_STARTED(R.string.day_not_started),
}

@Composable
fun DayBead(
    state: DayState,
    dayOfWeek: DayOfWeek,
    modifier: Modifier = Modifier,
    size: Dp = BeadSize,
) {
    val colors = AppTheme.colors
    // The app is English only, so the day name must not follow the device language.
    val description = stringResource(
        state.description,
        dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
    )
    val bead = modifier
        .size(size)
        .semantics { contentDescription = description }

    when (state) {
        DayState.DONE -> Box(bead.background(colors.brand, CircleShape), Alignment.Center) {
            BeadIcon(R.drawable.ic_check, colors.onBrand, size)
        }

        DayState.TODAY -> Box(
            bead
                .background(colors.surface, CircleShape)
                .border(2.5.dp, colors.ink, CircleShape),
        )

        // onIce and onTravel are made for the soft backgrounds and turn pale in dark mode.
        DayState.FREEZE -> Box(bead.background(colors.ice, CircleShape), Alignment.Center) {
            BeadIcon(R.drawable.ic_snowflake, colors.onBrand, size)
        }

        DayState.TRAVEL -> Box(bead.background(colors.travel, CircleShape), Alignment.Center) {
            BeadIcon(R.drawable.ic_plane, colors.onBrand, size)
        }

        DayState.MISSED -> Box(
            bead
                .background(colors.surface, CircleShape)
                .border(2.dp, colors.line, CircleShape),
            Alignment.Center,
        ) {
            BeadIcon(R.drawable.ic_minus, colors.ink3, size)
        }

        DayState.FUTURE, DayState.NOT_STARTED ->
            Box(bead.background(colors.surface2, CircleShape))
    }
}

@Composable
private fun BeadIcon(@DrawableRes icon: Int, tint: Color, beadSize: Dp) {
    Icon(
        painter = painterResource(icon),
        contentDescription = null,
        modifier = Modifier.size(beadSize * 20 / 36),
        tint = tint,
    )
}

@AppPreviews
@Composable
private fun DayBeadPreview() {
    PreviewStates {
        DayState.entries.forEach { DayBead(state = it, dayOfWeek = DayOfWeek.MONDAY) }
    }
}
