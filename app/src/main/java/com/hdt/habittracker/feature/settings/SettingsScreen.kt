package com.hdt.habittracker.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.R
import com.hdt.habittracker.core.notification.areNotificationsAllowed
import com.hdt.habittracker.core.notification.openNotificationSettings
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.AppSwitch
import com.hdt.habittracker.domain.Settings
import com.hdt.habittracker.domain.ThemeMode
import org.koin.androidx.compose.koinViewModel

@Composable
fun SettingsScreen(onOpenArchive: () -> Unit, onBack: () -> Unit) {
    val viewModel: SettingsViewModel = koinViewModel()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var isAllowed by remember { mutableStateOf(context.areNotificationsAllowed()) }
    LifecycleResumeEffect(context) {
        isAllowed = context.areNotificationsAllowed()
        onPauseOrDispose {}
    }
    BackHandler(onBack = onBack)
    SettingsContent(
        settings = settings,
        isBlocked = !isAllowed,
        version = remember(context) { context.versionName() },
        onRemindersOnChange = viewModel::onRemindersOnChange,
        onOpenNotificationSettings = { context.openNotificationSettings() },
        onOpenArchive = onOpenArchive,
        onThemeChange = viewModel::onThemeChange,
        onOpenPrivacyPolicy = { context.openPrivacyPolicy() },
        onBack = onBack,
    )
}

private fun Context.versionName(): String =
    packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()

private fun Context.openPrivacyPolicy() {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, getString(R.string.settings_privacy_url).toUri()))
    } catch (_: ActivityNotFoundException) {
        // The browser can be disabled, for example by parental controls.
        Toast.makeText(this, R.string.settings_no_browser, Toast.LENGTH_SHORT).show()
    }
}

/** [isBlocked] is true while Android does not let the app show notifications. */
@Composable
private fun SettingsContent(
    settings: Settings?,
    isBlocked: Boolean,
    version: String,
    onRemindersOnChange: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenArchive: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TopBar(onBack)
            if (settings != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Dimens.screenPadding, vertical = Dimens.blockSpacing),
                    verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing),
                ) {
                    Card {
                        RemindersRow(isOn = settings.remindersOn, onChange = onRemindersOnChange)
                        if (isBlocked) BlockedRow(onClick = onOpenNotificationSettings)
                        LinkRow(
                            text = stringResource(R.string.settings_archived),
                            onClick = onOpenArchive,
                            icon = R.drawable.ic_archive,
                        )
                    }
                    ThemePicker(selected = settings.theme, onSelect = onThemeChange)
                    Card {
                        LinkRow(
                            text = stringResource(R.string.settings_privacy),
                            onClick = onOpenPrivacyPolicy,
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_version, version),
                        modifier = Modifier.fillMaxWidth(),
                        color = AppTheme.colors.ink2,
                        textAlign = TextAlign.Center,
                        style = AppType.label,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopBar(onBack: () -> Unit) {
    Row(
        // The arrow lines up with the content below: its touch target is 12 dp wider on each side.
        modifier = Modifier.padding(start = Dimens.screenPadding - 12.dp, end = Dimens.screenPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(Dimens.minTouchTarget)) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_left),
                contentDescription = stringResource(R.string.settings_back),
                tint = AppTheme.colors.ink,
            )
        }
        Text(
            text = stringResource(R.string.settings_title),
            modifier = Modifier.semantics { heading() },
            color = AppTheme.colors.ink,
            style = AppType.title,
        )
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(AppTheme.colors.surface),
        content = content,
    )
}

@Composable
private fun RemindersRow(isOn: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(
        text = stringResource(R.string.settings_reminders),
        icon = R.drawable.ic_bell,
        modifier = Modifier.toggleable(value = isOn, role = Role.Switch, onValueChange = onChange),
    ) {
        AppSwitch(checked = isOn, onCheckedChange = null)
    }
}

/** Belongs to the reminders row above it, so its text starts where the text of that row does. */
@Composable
private fun BlockedRow(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp + Dimens.icon + 12.dp, end = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = stringResource(R.string.notifications_blocked),
            color = AppTheme.colors.ink2,
            style = AppType.label,
        )
    }
}

@Composable
private fun LinkRow(text: String, onClick: () -> Unit, @DrawableRes icon: Int? = null) {
    SettingRow(
        text = text,
        icon = icon,
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            modifier = Modifier.size(Dimens.icon),
            tint = AppTheme.colors.ink3,
        )
    }
}

@Composable
private fun SettingRow(
    text: String,
    @DrawableRes icon: Int?,
    modifier: Modifier,
    trailing: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(Dimens.icon),
                tint = AppTheme.colors.ink,
            )
        }
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            color = AppTheme.colors.ink,
            style = AppType.title,
        )
        trailing()
    }
}

@Composable
private fun ThemePicker(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val colors = AppTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing)) {
        Text(
            text = stringResource(R.string.settings_theme),
            modifier = Modifier.semantics { heading() },
            color = colors.ink2,
            style = AppType.label,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface2, AppShapes.card)
                .padding(4.dp)
                .selectableGroup(),
        ) {
            ThemeMode.entries.forEach { theme ->
                val isSelected = theme == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Dimens.minTouchTarget)
                        .clip(AppShapes.control)
                        .background(if (isSelected) colors.cta else Color.Transparent)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(theme) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(theme.label),
                        color = if (isSelected) colors.onCta else colors.ink2,
                        textAlign = TextAlign.Center,
                        style = AppType.label,
                    )
                }
            }
        }
    }
}

private val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
    }

@AppPreviews
@Composable
private fun SettingsPreview() = SettingsPreview(isBlocked = false)

@AppPreviews
@Composable
private fun SettingsBlockedPreview() = SettingsPreview(isBlocked = true)

@Composable
private fun SettingsPreview(isBlocked: Boolean) {
    HabitTrackerTheme {
        SettingsContent(
            settings = Settings(),
            isBlocked = isBlocked,
            version = "1.0",
            onRemindersOnChange = {},
            onOpenNotificationSettings = {},
            onOpenArchive = {},
            onThemeChange = {},
            onOpenPrivacyPolicy = {},
            onBack = {},
        )
    }
}
