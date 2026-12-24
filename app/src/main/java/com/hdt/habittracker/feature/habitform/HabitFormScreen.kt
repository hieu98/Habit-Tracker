package com.hdt.habittracker.feature.habitform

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitColors
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.BigButton
import com.hdt.habittracker.core.ui.icon
import com.hdt.habittracker.core.ui.label
import com.hdt.habittracker.domain.HabitNameError
import com.hdt.habittracker.domain.HabitTemplate
import com.hdt.habittracker.domain.MAX_HABIT_NAME_LENGTH
import com.hdt.habittracker.domain.TimeOfDay
import com.hdt.habittracker.domain.habitNameError
import com.hdt.habittracker.domain.habitNameLength
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

private val DefaultReminderTime: LocalTime = LocalTime.of(8, 0)

/** Above this font scale the four times of day no longer fit side by side. */
private const val MAX_FONT_SCALE_ONE_ROW = 1.1f

private const val KEYBOARD_CLOSE_LIMIT_MILLIS = 1_000L

/**
 * Creates a habit when [habitId] is [NEW_HABIT_ID], edits the stored one otherwise. A new habit
 * starts from [template], if there is one.
 */
@Composable
fun HabitFormScreen(
    habitId: Long,
    template: HabitTemplate?,
    onSaved: () -> Unit,
    onBack: () -> Unit,
) {
    val newForm = template?.toForm(name = stringResource(template.label)) ?: HabitForm()
    val viewModel: HabitFormViewModel = koinViewModel { parametersOf(habitId, newForm) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnSaved by rememberUpdatedState(onSaved)
    LaunchedEffect(viewModel) {
        viewModel.saved.collect { currentOnSaved() }
    }
    HabitFormContent(
        uiState = uiState,
        onNameChange = viewModel::onNameChange,
        onEmojiChange = viewModel::onEmojiChange,
        onColorChange = viewModel::onColorChange,
        onTimeOfDayChange = viewModel::onTimeOfDayChange,
        onReminderTimeChange = viewModel::onReminderTimeChange,
        onSave = viewModel::onSave,
        onBack = onBack,
    )
}

private fun HabitTemplate.toForm(name: String) = HabitForm(
    name = name,
    emoji = emoji,
    colorIndex = colorIndex,
    timeOfDay = timeOfDay,
)

@Composable
internal fun HabitFormContent(
    uiState: HabitFormUiState,
    onNameChange: (String) -> Unit,
    onEmojiChange: (String) -> Unit,
    onColorChange: (Int) -> Unit,
    onTimeOfDayChange: (TimeOfDay) -> Unit,
    onReminderTimeChange: (LocalTime?) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
) {
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    val leave = {
        if (uiState is HabitFormUiState.Content && uiState.hasChanges) {
            showDiscardDialog = true
        } else {
            onBack()
        }
    }
    BackHandler(onBack = leave)

    // safeDrawing also covers the keyboard, so the focused name field stays visible.
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { innerPadding ->
        if (uiState is HabitFormUiState.Content) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
            ) {
                TopBar(isNew = uiState.isNew, onBack = leave)
                Fields(
                    uiState = uiState,
                    onNameChange = onNameChange,
                    onEmojiChange = onEmojiChange,
                    onColorChange = onColorChange,
                    onTimeOfDayChange = onTimeOfDayChange,
                    onReminderTimeChange = onReminderTimeChange,
                    onSave = onSave,
                )
            }
        }
    }

    if (showDiscardDialog) {
        DiscardDialog(
            onKeepEditing = { showDiscardDialog = false },
            onDiscard = onBack,
        )
    }
}

@Composable
private fun TopBar(isNew: Boolean, onBack: () -> Unit) {
    Row(
        // The arrow lines up with the content below: its touch target is 12 dp wider on each side.
        modifier = Modifier.padding(start = Dimens.screenPadding - 12.dp, end = Dimens.screenPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(Dimens.minTouchTarget)) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_left),
                contentDescription = stringResource(R.string.habit_form_back),
                tint = AppTheme.colors.ink,
            )
        }
        Text(
            text = stringResource(
                if (isNew) R.string.habit_form_new_title else R.string.habit_form_edit_title,
            ),
            modifier = Modifier.semantics { heading() },
            color = AppTheme.colors.ink,
            style = AppType.title,
        )
    }
}

@Composable
private fun Fields(
    uiState: HabitFormUiState.Content,
    onNameChange: (String) -> Unit,
    onEmojiChange: (String) -> Unit,
    onColorChange: (Int) -> Unit,
    onTimeOfDayChange: (TimeOfDay) -> Unit,
    onReminderTimeChange: (LocalTime?) -> Unit,
    onSave: () -> Unit,
) {
    val form = uiState.form
    val nameFocus = remember { FocusRequester() }
    var showEmojiSheet by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val keyboardInsets = WindowInsets.ime
    val density = LocalDensity.current
    // A sheet that opens while the keyboard is up stays in the wrong place, and the keyboard then
    // covers its emoji field. The limit is there so that the button always does something.
    val openEmojiSheet: () -> Unit = {
        scope.launch {
            keyboard?.hide()
            withTimeoutOrNull(KEYBOARD_CLOSE_LIMIT_MILLIS) {
                while (keyboardInsets.getBottom(density) > 0) withFrameNanos {}
            }
            showEmojiSheet = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenPadding, vertical = Dimens.blockSpacing),
        verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing),
    ) {
        EmojiButton(
            emoji = form.emoji,
            colorIndex = form.colorIndex,
            onClick = openEmojiSheet,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        NameField(
            name = form.name,
            error = uiState.nameError,
            onNameChange = onNameChange,
            modifier = Modifier.focusRequester(nameFocus),
        )
        ColorPicker(selected = form.colorIndex, onSelect = onColorChange)
        TimeOfDayPicker(selected = form.timeOfDay, onSelect = onTimeOfDayChange)
        ReminderRow(
            time = form.reminderTime,
            onClick = { showTimePicker = true },
            onEnabledChange = { onReminderTimeChange(if (it) DefaultReminderTime else null) },
        )
        BigButton(
            text = stringResource(
                if (uiState.isNew) R.string.habit_form_save_new else R.string.habit_form_save_edit,
            ),
            onClick = {
                onSave()
                // Scrolls back to the field, which can be off screen with a large font.
                if (habitNameError(form.name) != null) nameFocus.requestFocus()
            },
        )
    }

    if (showEmojiSheet) {
        EmojiSheet(
            selected = form.emoji,
            colorIndex = form.colorIndex,
            onSelect = onEmojiChange,
            onDismiss = { showEmojiSheet = false },
        )
    }
    if (showTimePicker) {
        ReminderTimeDialog(
            initialTime = form.reminderTime ?: DefaultReminderTime,
            onConfirm = {
                onReminderTimeChange(it)
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }
}

@Composable
private fun EmojiButton(
    emoji: String,
    colorIndex: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(AppShapes.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .background(AppTheme.colors.emojiTile(colorIndex), AppShapes.control),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = emoji, fontSize = with(LocalDensity.current) { 56.dp.toSp() })
        }
        Text(
            text = stringResource(R.string.habit_form_change_emoji),
            color = AppTheme.colors.ink2,
            style = AppType.label,
        )
    }
}

@Composable
private fun NameField(
    name: String,
    error: HabitNameError?,
    onNameChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    // The field has to see each key press in the same frame, or the cursor can jump.
    var text by remember { mutableStateOf(name) }
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val label = stringResource(R.string.habit_form_name)
    val errorText = when (error) {
        null -> null
        HabitNameError.EMPTY -> stringResource(R.string.habit_form_name_empty)
        HabitNameError.TOO_LONG ->
            stringResource(R.string.habit_form_name_too_long, MAX_HABIT_NAME_LENGTH)
    }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing)) {
        BasicTextField(
            value = text,
            onValueChange = {
                // Pasted text can hold line breaks even in a single line field.
                text = it.replace('\n', ' ')
                onNameChange(text)
            },
            modifier = modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = label
                    if (errorText != null) error(errorText)
                },
            textStyle = AppType.title.copy(color = colors.ink),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            singleLine = true,
            interactionSource = interactionSource,
            cursorBrush = SolidColor(colors.ink),
        ) { innerTextField ->
            FieldBox(isFocused = isFocused, isError = errorText != null) {
                Box(Modifier.weight(1f)) {
                    if (text.isEmpty()) {
                        Text(
                            text = label,
                            modifier = Modifier.clearAndSetSemantics {},
                            color = colors.ink3,
                            maxLines = 1,
                            style = AppType.title,
                        )
                    }
                    innerTextField()
                }
                Text(
                    text = stringResource(
                        R.string.habit_form_name_count,
                        habitNameLength(text),
                        MAX_HABIT_NAME_LENGTH,
                    ),
                    color = if (error == HabitNameError.TOO_LONG) colors.danger else colors.ink3,
                    style = AppType.label,
                )
            }
        }
        if (errorText != null) FieldError(errorText)
    }
}

/** The frame of a text field. */
@Composable
internal fun FieldBox(
    isFocused: Boolean,
    isError: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .heightIn(min = 60.dp)
            .background(colors.surface, AppShapes.card)
            .border(
                width = 2.dp,
                color = when {
                    isError -> colors.danger
                    isFocused -> colors.ink
                    else -> colors.line
                },
                shape = AppShapes.card,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun FieldError(text: String) {
    Text(
        text = text,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = AppTheme.colors.danger,
        style = AppType.label,
    )
}

/** Two rows of four: eight 48 dp touch targets do not fit side by side on a 360 dp screen. */
@Composable
private fun ColorPicker(selected: Int, onSelect: (Int) -> Unit) {
    val colors = AppTheme.colors
    val names = stringArrayResource(R.array.habit_colors)
    Column(Modifier.selectableGroup()) {
        HabitColors.indices.chunked(4).forEach { row ->
            Row {
                row.forEach { index ->
                    val isSelected = index == selected
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .clip(CircleShape)
                                .selectable(
                                    selected = isSelected,
                                    role = Role.RadioButton,
                                    onClick = { onSelect(index) },
                                )
                                .semantics { contentDescription = names[index] },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(HabitColors[index], CircleShape)
                                    .border(
                                        width = 2.5.dp,
                                        color = if (isSelected) colors.ink else Color.Transparent,
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = colors.onBrand,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeOfDayPicker(selected: TimeOfDay, onSelect: (TimeOfDay) -> Unit) {
    val perRow = if (LocalDensity.current.fontScale > MAX_FONT_SCALE_ONE_ROW) 2 else 4
    Column(
        modifier = Modifier.selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
    ) {
        TimeOfDay.entries.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.rowSpacing)) {
                row.forEach { timeOfDay ->
                    TimeOfDayOption(
                        timeOfDay = timeOfDay,
                        isSelected = timeOfDay == selected,
                        onClick = { onSelect(timeOfDay) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeOfDayOption(
    timeOfDay: TimeOfDay,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val content = if (isSelected) colors.onCta else colors.ink
    Column(
        modifier = modifier
            .heightIn(min = 76.dp)
            .clip(AppShapes.card)
            .background(if (isSelected) colors.cta else colors.surface)
            .border(1.5.dp, if (isSelected) colors.cta else colors.line, AppShapes.card)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(timeOfDay.icon),
            contentDescription = null,
            modifier = Modifier.size(Dimens.icon),
            tint = content,
        )
        Text(
            text = stringResource(timeOfDay.label),
            color = content,
            textAlign = TextAlign.Center,
            style = AppType.label,
        )
    }
}

/** The switch turns the reminder on and off, the rest of the row opens the time picker. */
@Composable
private fun ReminderRow(
    time: LocalTime?,
    onClick: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
) {
    val colors = AppTheme.colors
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val label = stringResource(R.string.habit_form_reminder)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(colors.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_bell),
            contentDescription = null,
            modifier = Modifier.size(Dimens.icon),
            tint = colors.ink,
        )
        Column(Modifier.weight(1f)) {
            Text(text = label, color = colors.ink, style = AppType.title)
            Text(
                text = if (time == null) {
                    stringResource(R.string.habit_form_reminder_off)
                } else {
                    time.format(is24Hour)
                },
                color = colors.ink2,
                style = AppType.label,
            )
        }
        Switch(
            checked = time != null,
            onCheckedChange = onEnabledChange,
            modifier = Modifier.semantics { contentDescription = label },
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onBrand,
                checkedTrackColor = colors.brand,
                uncheckedThumbColor = colors.surface,
                uncheckedTrackColor = colors.line,
                uncheckedBorderColor = colors.line,
            ),
        )
    }
}

private fun LocalTime.format(is24Hour: Boolean): String =
    format(DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", Locale.US))

@AppPreviews
@Composable
private fun NewHabitPreview() {
    FormPreview(HabitFormUiState.Content(isNew = true, initialForm = HabitForm()))
}

@AppPreviews
@Composable
private fun EditHabitPreview() {
    FormPreview(
        HabitFormUiState.Content(
            isNew = false,
            initialForm = HabitForm(
                name = "Read 2 pages",
                emoji = "📖",
                colorIndex = 4,
                timeOfDay = TimeOfDay.EVENING,
                reminderTime = LocalTime.of(21, 30),
            ),
        ),
    )
}

@AppPreviews
@Composable
private fun NameErrorPreview() {
    FormPreview(
        HabitFormUiState.Content(isNew = true, initialForm = HabitForm(), saveAttempted = true),
    )
}

@Composable
private fun FormPreview(uiState: HabitFormUiState) {
    HabitTrackerTheme {
        HabitFormContent(
            uiState = uiState,
            onNameChange = {},
            onEmojiChange = {},
            onColorChange = {},
            onTimeOfDayChange = {},
            onReminderTimeChange = {},
            onSave = {},
            onBack = {},
        )
    }
}
