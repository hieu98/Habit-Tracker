package com.hdt.habittracker.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType

/** Tapping the check button never triggers [onClick]. [bestStreak] shows once [streak] is lost. */
@Composable
fun HabitRow(
    name: String,
    emoji: String,
    colorIndex: Int,
    streak: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bestStreak: Int = 0,
) {
    val colors = AppTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(colors.surface)
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EmojiTile(emoji = emoji, colorIndex = colorIndex)
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                color = colors.ink,
                overflow = TextOverflow.Ellipsis,
                maxLines = 2,
                style = AppType.title,
            )
            Text(
                text = when {
                    streak > 0 -> stringResource(R.string.habit_streak, streak)
                    bestStreak == 1 -> stringResource(R.string.habit_best_one)
                    bestStreak > 1 -> stringResource(R.string.habit_best_other, bestStreak)
                    else -> stringResource(R.string.habit_no_streak)
                },
                color = colors.ink2,
                style = AppType.label,
            )
        }
        CheckButton(checked = checked, onCheckedChange = onCheckedChange, habitName = name)
    }
}

@Composable
internal fun EmojiTile(
    emoji: String,
    colorIndex: Int,
    size: Dp = 48.dp,
    shape: Shape = AppShapes.control,
) {
    Box(
        modifier = Modifier
            .size(size)
            .background(AppTheme.colors.emojiTile(colorIndex), shape)
            // Next to the name the emoji is only decoration.
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        // Sized in dp: the tile does not grow with the font scale.
        Text(text = emoji, fontSize = with(LocalDensity.current) { (size * 28 / 48).toSp() })
    }
}

@AppPreviews
@Composable
private fun HabitRowPreview() {
    PreviewStates {
        HabitRow(
            name = "Read 2 pages",
            emoji = "📖",
            colorIndex = 0,
            streak = 0,
            checked = false,
            onCheckedChange = {},
            onClick = {},
        )
        HabitRow(
            name = "Phone away for 10 minutes now",
            emoji = "📵",
            colorIndex = 5,
            streak = 12,
            checked = true,
            onCheckedChange = {},
            onClick = {},
        )
    }
}
