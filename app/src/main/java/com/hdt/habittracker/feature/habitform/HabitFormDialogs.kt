package com.hdt.habittracker.feature.habitform

import android.graphics.Paint
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.EmojiSupportMatch
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.BigButton
import com.hdt.habittracker.core.ui.BigButtonStyle
import com.hdt.habittracker.domain.isSingleEmoji
import java.time.LocalTime
import kotlinx.coroutines.launch

/** All of them exist in the emoji font of Android 8, the oldest version the app runs on. */
private val HabitEmojis = listOf(
    "💧", "🏃", "🚶", "🤸",
    "🧘", "💪", "🚴", "🍎",
    "🥗", "💊", "😴", "🌙",
    "📵", "📖", "📝", "🎯",
    "💻", "🎨", "🎵", "🌱",
    "🌿", "☀️", "☕", "🐶",
    "❤️", "🙏", "😊", "💰",
)

@Composable
internal fun DiscardDialog(onKeepEditing: () -> Unit, onDiscard: () -> Unit) {
    @OptIn(ExperimentalMaterial3Api::class)
    BasicAlertDialog(onDismissRequest = onKeepEditing) {
        Column(
            modifier = Modifier
                .clip(AppShapes.dialog)
                .background(AppTheme.colors.surface)
                .verticalScroll(rememberScrollState())
                .padding(Dimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.discard_title),
                modifier = Modifier
                    .padding(bottom = Dimens.rowSpacing)
                    .semantics { heading() },
                color = AppTheme.colors.ink,
                textAlign = TextAlign.Center,
                style = AppType.heading2,
            )
            BigButton(text = stringResource(R.string.discard_keep), onClick = onKeepEditing)
            BigButton(
                text = stringResource(R.string.discard_confirm),
                onClick = onDiscard,
                style = BigButtonStyle.SECONDARY,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EmojiSheet(
    selected: String,
    colorIndex: Int,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var isTyping by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = AppShapes.sheet,
        containerColor = AppTheme.colors.surface,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f),
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = 12.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .background(AppTheme.colors.line, CircleShape),
            )
        },
    ) {
        // The sheet has its own window, so the setting of MainActivity does not reach it.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window?.isNavigationBarContrastEnforced = false
            }
        }
        val selectAndClose = { emoji: String ->
            onSelect(emoji)
            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
            Unit
        }
        if (isTyping) {
            BackHandler { isTyping = false }
            EmojiInput(onSelect = selectAndClose)
        } else {
            EmojiGrid(
                selected = selected,
                colorIndex = colorIndex,
                onSelect = selectAndClose,
                onType = { isTyping = true },
            )
        }
    }
}

/** Takes any emoji from the keyboard, [onSelect] gets only one that the device can draw. */
@Composable
private fun EmojiInput(onSelect: (String) -> Unit) {
    val colors = AppTheme.colors
    var text by rememberSaveable { mutableStateOf("") }
    var isRejected by rememberSaveable { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    val hint = stringResource(R.string.habit_form_emoji_hint)
    val errorText = if (isRejected) stringResource(R.string.habit_form_emoji_error) else null
    // No cache: the emoji font may finish loading between two tries.
    val textMeasurer = rememberTextMeasurer(cacheSize = 0)
    val submit = {
        if (isSingleEmoji(text) && textMeasurer.canDraw(text)) {
            onSelect(text)
        } else {
            isRejected = true
        }
    }
    // Opens the keyboard too.
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(
        modifier = Modifier
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(
                start = Dimens.screenPadding,
                end = Dimens.screenPadding,
                bottom = Dimens.screenPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing)) {
            BasicTextField(
                value = text,
                onValueChange = {
                    text = it
                    isRejected = false
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .semantics {
                        contentDescription = hint
                        if (errorText != null) error(errorText)
                    },
                // The line is taller than the emoji, or the field cuts it off.
                textStyle = with(LocalDensity.current) {
                    AppType.title.copy(
                        color = colors.ink,
                        fontSize = 28.dp.toSp(),
                        lineHeight = 36.dp.toSp(),
                    )
                },
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions { submit() },
                singleLine = true,
                interactionSource = interactionSource,
                cursorBrush = SolidColor(colors.ink),
            ) { innerTextField ->
                FieldBox(isFocused = isFocused, isError = isRejected) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) {
                            Text(
                                text = hint,
                                modifier = Modifier.clearAndSetSemantics {},
                                color = colors.ink3,
                                style = AppType.title,
                            )
                        }
                        innerTextField()
                    }
                }
            }
            if (errorText != null) FieldError(errorText)
        }
        BigButton(text = stringResource(R.string.habit_form_emoji_confirm), onClick = submit)
    }
}

/**
 * Whether the system font has [emoji], or else the newer emoji font that Compose loads by itself.
 *
 * Compose does not tell when it uses that font, but the width of the text then changes. An emoji
 * that the font has only in parts is drawn as several pictures, so it comes out too wide.
 */
private fun TextMeasurer.canDraw(emoji: String): Boolean {
    if (Paint().hasGlyph(emoji)) return true
    // Large enough for the widths to differ clearly after rounding. A picture is about 1.2 wide.
    val fontSize = 100
    fun width(match: EmojiSupportMatch): Int {
        val style = TextStyle(
            fontSize = fontSize.sp,
            platformStyle = PlatformTextStyle(emojiSupportMatch = match),
        )
        return measure(emoji, style, density = Density(1f)).size.width
    }
    val width = width(EmojiSupportMatch.Default)
    return width != width(EmojiSupportMatch.None) && width < fontSize * 1.5f
}

@Composable
private fun EmojiGrid(
    selected: String,
    colorIndex: Int,
    onSelect: (String) -> Unit,
    onType: () -> Unit,
) {
    val colors = AppTheme.colors
    val emojiSize = with(LocalDensity.current) { 36.dp.toSp() }
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(
            start = Dimens.screenPadding,
            end = Dimens.screenPadding,
            bottom = Dimens.screenPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(AppShapes.card)
                        .background(colors.surface)
                        .border(2.dp, colors.line, AppShapes.card)
                        .clickable(role = Role.Button, onClick = onType),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_plus),
                        contentDescription = stringResource(R.string.habit_form_emoji_custom),
                        modifier = Modifier.size(Dimens.icon),
                        tint = colors.ink,
                    )
                }
            }
        }
        items(if (selected in HabitEmojis) HabitEmojis else listOf(selected) + HabitEmojis) { emoji ->
            val isSelected = emoji == selected
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(AppShapes.card)
                        .background(if (isSelected) colors.emojiTile(colorIndex) else colors.surface2)
                        .border(
                            width = 2.5.dp,
                            color = if (isSelected) colors.ink else Color.Transparent,
                            shape = AppShapes.card,
                        )
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(emoji) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = emoji, fontSize = emojiSize)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReminderTimeDialog(
    initialTime: LocalTime,
    onConfirm: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
    // The clock face does not fit a phone in landscape, typing the time does.
    val windowHeight = LocalWindowInfo.current.containerDpSize.height
    val fitsClock = windowHeight >= TimePickerDialogDefaults.MinHeightForTimePicker
    var showClock by remember { mutableStateOf(true) }
    val displayMode =
        if (fitsClock && showClock) TimePickerDisplayMode.Picker else TimePickerDisplayMode.Input
    TimePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text(stringResource(R.string.habit_form_time_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.habit_form_time_cancel))
            }
        },
        title = {
            Text(
                text = stringResource(R.string.habit_form_reminder_time),
                modifier = Modifier.padding(bottom = Dimens.screenPadding),
                color = AppTheme.colors.ink2,
                style = AppType.label,
            )
        },
        modeToggleButton = {
            if (fitsClock) {
                TimePickerDialogDefaults.DisplayModeToggle(
                    onDisplayModeChange = { showClock = !showClock },
                    displayMode = displayMode,
                )
            }
        },
    ) {
        if (displayMode == TimePickerDisplayMode.Picker) TimePicker(state) else TimeInput(state)
    }
}

@AppPreviews
@Composable
private fun DiscardDialogPreview() {
    HabitTrackerTheme { DiscardDialog(onKeepEditing = {}, onDiscard = {}) }
}

@AppPreviews
@Composable
private fun EmojiGridPreview() {
    HabitTrackerTheme {
        Box(Modifier.background(AppTheme.colors.surface)) {
            EmojiGrid(selected = "👨‍👩‍👧", colorIndex = 4, onSelect = {}, onType = {})
        }
    }
}

@AppPreviews
@Composable
private fun EmojiInputPreview() {
    HabitTrackerTheme {
        Box(Modifier.background(AppTheme.colors.surface)) { EmojiInput(onSelect = {}) }
    }
}
