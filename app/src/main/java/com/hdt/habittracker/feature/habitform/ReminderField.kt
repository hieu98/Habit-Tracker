package com.hdt.habittracker.feature.habitform

import android.Manifest
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.hdt.habittracker.R
import com.hdt.habittracker.core.notification.areNotificationsAllowed
import com.hdt.habittracker.core.notification.openNotificationSettings
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.ui.AppBottomSheet
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.AppSwitch
import com.hdt.habittracker.core.ui.BigButton
import com.hdt.habittracker.core.ui.BigButtonStyle
import com.hdt.habittracker.core.ui.PreviewStates
import com.hdt.habittracker.core.ui.format
import java.time.LocalTime
import kotlinx.coroutines.launch

private val DefaultReminderTime: LocalTime = LocalTime.of(8, 0)

/**
 * The reminder row with the time picker, the explanation (screen 18) and the Android dialog.
 *
 * After a refusal the form keeps the chosen [time] and the row shows that notifications are off
 * (screen 28), so that the reminder starts to work as soon as they are allowed.
 *
 * [remindersOn] is the switch for all habits in Settings.
 */
@Composable
internal fun ReminderField(
    time: LocalTime?,
    remindersOn: Boolean,
    onTimeChange: (LocalTime?) -> Unit,
    afterKeyboardCloses: (action: () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var isAllowed by remember { mutableStateOf(context.areNotificationsAllowed()) }
    LifecycleResumeEffect(context) {
        isAllowed = context.areNotificationsAllowed()
        onPauseOrDispose {}
    }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var showExplanation by rememberSaveable { mutableStateOf(false) }
    // Kept until the Android dialog is answered.
    var requestedTime by rememberSaveable { mutableStateOf(DefaultReminderTime) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        isAllowed = context.areNotificationsAllowed()
        onTimeChange(requestedTime)
    }
    val turnOn = { newTime: LocalTime ->
        // Android remembers a refusal, so the app asks only the first time.
        val canAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        if (isAllowed || !canAsk) {
            onTimeChange(newTime)
        } else {
            requestedTime = newTime
            afterKeyboardCloses { showExplanation = true }
        }
    }

    val isBlocked = time != null && !isAllowed
    ReminderRow(
        time = time,
        isBlocked = isBlocked,
        remindersOn = remindersOn,
        onClick = { if (isBlocked) context.openNotificationSettings() else showTimePicker = true },
        onEnabledChange = { enabled ->
            when {
                isBlocked -> context.openNotificationSettings()
                enabled -> turnOn(DefaultReminderTime)
                else -> onTimeChange(null)
            }
        },
    )

    if (showTimePicker) {
        ReminderTimeDialog(
            initialTime = time ?: DefaultReminderTime,
            onConfirm = {
                showTimePicker = false
                turnOn(it)
            },
            onDismiss = { showTimePicker = false },
        )
    }
    if (showExplanation) {
        ReminderSheet(
            time = requestedTime,
            onConfirm = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onDismiss = { showExplanation = false },
        )
    }
}

/** The switch turns the reminder on and off, the rest of the row opens the time picker. */
@Composable
private fun ReminderRow(
    time: LocalTime?,
    isBlocked: Boolean,
    remindersOn: Boolean,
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
                text = when {
                    isBlocked -> stringResource(R.string.notifications_blocked)
                    time == null -> stringResource(R.string.habit_form_reminder_off)
                    else -> time.format(is24Hour)
                },
                color = colors.ink2,
                style = AppType.label,
            )
            if (time != null && !isBlocked && !remindersOn) {
                Text(
                    text = stringResource(R.string.habit_form_reminders_off),
                    color = colors.ink2,
                    style = AppType.label,
                )
            }
        }
        AppSwitch(
            checked = time != null && !isBlocked,
            onCheckedChange = onEnabledChange,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderSheet(time: LocalTime, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } }
    AppBottomSheet(onDismiss = onDismiss, sheetState = sheetState) {
        ReminderExplanation(
            time = time,
            onConfirm = {
                onConfirm()
                close()
            },
            onDismiss = { close() },
        )
    }
}

@Composable
private fun ReminderExplanation(time: LocalTime, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = AppTheme.colors
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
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
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                // 8 AM reads better than 8:00 AM in a sentence. On a 24 hour clock 08:00 stays.
                text = stringResource(
                    R.string.reminder_ask_title,
                    time.format(is24Hour).let { if (is24Hour) it else it.replace(":00", "") },
                ),
                modifier = Modifier.semantics { heading() },
                color = colors.ink,
                textAlign = TextAlign.Center,
                style = AppType.heading2,
            )
            Text(
                text = stringResource(R.string.reminder_ask_text),
                color = colors.ink2,
                textAlign = TextAlign.Center,
                style = AppType.body,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing)) {
            BigButton(text = stringResource(R.string.reminder_ask_confirm), onClick = onConfirm)
            BigButton(
                text = stringResource(R.string.reminder_ask_later),
                onClick = onDismiss,
                style = BigButtonStyle.TEXT,
            )
        }
    }
}

@AppPreviews
@Composable
private fun ReminderRowPreview() {
    val time = LocalTime.of(21, 30)
    PreviewStates {
        ReminderRowPreview(time = null)
        ReminderRowPreview(time = time)
        ReminderRowPreview(time = time, isBlocked = true)
        ReminderRowPreview(time = time, remindersOn = false)
    }
}

@Composable
private fun ReminderRowPreview(
    time: LocalTime?,
    isBlocked: Boolean = false,
    remindersOn: Boolean = true,
) {
    ReminderRow(
        time = time,
        isBlocked = isBlocked,
        remindersOn = remindersOn,
        onClick = {},
        onEnabledChange = {},
    )
}

@AppPreviews
@Composable
private fun ReminderExplanationPreview() {
    PreviewStates {
        ReminderExplanation(time = DefaultReminderTime, onConfirm = {}, onDismiss = {})
    }
}
