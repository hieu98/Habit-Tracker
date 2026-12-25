package com.hdt.habittracker.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.PreviewStates
import com.hdt.habittracker.domain.HomeBanner
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun HomeBannerCard(banner: HomeBanner, freezesLeft: Int, onClose: () -> Unit) {
    val colors = AppTheme.colors
    when (banner) {
        is HomeBanner.FreezeUsed -> BannerCard(
            title = if (banner.days.size == 1) {
                stringResource(R.string.banner_freeze_title_one, banner.savedStreak)
            } else {
                stringResource(
                    R.string.banner_freeze_title_other,
                    banner.days.size,
                    banner.savedStreak,
                )
            },
            text = stringResource(
                R.string.banner_freeze_text,
                weekdays(banner.days),
                freezeCount(freezesLeft),
            ),
            container = colors.iceSoft,
            content = colors.onIce,
            onClose = onClose,
        )
        is HomeBanner.StreakLost -> BannerCard(
            title = if (banner.best == 1) {
                stringResource(R.string.banner_lost_title_one)
            } else {
                stringResource(R.string.banner_lost_title_other, banner.best)
            },
            text = stringResource(R.string.banner_lost_text),
            container = colors.brand,
            content = colors.onBrand,
            onClose = onClose,
        )
    }
}

@Composable
private fun weekdays(days: List<LocalDate>): String {
    val names = days.map { it.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US) }
    var joined = names.first()
    names.drop(1).forEach { joined = stringResource(R.string.banner_freeze_days, joined, it) }
    return joined
}

@Composable
private fun BannerCard(
    title: String,
    text: String,
    container: Color,
    content: Color,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(container, AppShapes.card)
            // The close button brings its own space.
            .padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = title, color = content, style = AppType.title)
            Text(text = text, color = content, style = AppType.body)
        }
        IconButton(onClick = onClose, modifier = Modifier.size(Dimens.minTouchTarget)) {
            Icon(
                painter = painterResource(R.drawable.ic_x),
                contentDescription = stringResource(R.string.banner_close),
                tint = content,
            )
        }
    }
}

@AppPreviews
@Composable
private fun HomeBannerCardPreview() {
    val monday = LocalDate.of(2027, 1, 4)
    PreviewStates {
        HomeBannerCard(HomeBanner.FreezeUsed(listOf(monday), 10), freezesLeft = 1, onClose = {})
        HomeBannerCard(
            HomeBanner.FreezeUsed(listOf(monday, monday.plusDays(1)), 14),
            freezesLeft = 0,
            onClose = {},
        )
        HomeBannerCard(HomeBanner.StreakLost(12, monday), freezesLeft = 1, onClose = {})
    }
}
