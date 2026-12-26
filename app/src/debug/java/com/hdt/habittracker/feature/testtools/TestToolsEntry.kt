package com.hdt.habittracker.feature.testtools

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.hdt.habittracker.R
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.AdStepState
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.paywall.Paywall
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.ui.AppSwitch
import com.hdt.habittracker.core.ui.KeepDialogWindowLight
import com.hdt.habittracker.domain.AdNetworkId
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** The row at the end of Settings and the screen it opens, SPEC-MONETIZATION section 7. */
@Composable
fun TestToolsEntry() {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Card {
        Text(
            text = stringResource(R.string.test_tools),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { isOpen = true }
                .padding(16.dp),
            color = AppTheme.colors.ink,
            style = AppType.title,
        )
    }
    if (isOpen) {
        Dialog(
            onDismissRequest = { isOpen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            KeepDialogWindowLight()
            TestToolsScreen(onClose = { isOpen = false })
        }
    }
}

@Composable
private fun TestToolsScreen(onClose: () -> Unit) {
    val remote = koinInject<RemoteValues>()
    val config = koinInject<ConfigRepository>()
    val ads = koinInject<AdManager>()
    val paywall = koinInject<Paywall>()
    val viewModel = viewModel { TestToolsViewModel(remote, config, ads, paywall) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val isResumed = remember(lifecycle) {
        lifecycle.currentStateFlow
            .map { it == Lifecycle.State.RESUMED }
            .stateIn(scope, SharingStarted.Eagerly, false)
    }
    LaunchedEffect(viewModel) {
        while (true) {
            viewModel.refresh()
            delay(1.seconds)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppTheme.colors.bg)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenPadding, vertical = Dimens.blockSpacing),
        verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing),
    ) {
        Button(R.string.test_tools_close, onClose)
        Card {
            val isConnected = remember { FirebaseApp.getApps(context).isNotEmpty() }
            Line(
                stringResource(
                    if (isConnected) R.string.test_tools_firebase_on else R.string.test_tools_firebase_off,
                ),
            )
            if (isConnected) PushToken()
        }
        Card {
            Title(R.string.test_tools_actions)
            Button(R.string.test_tools_reload) { viewModel.reload() }
            Button(R.string.test_tools_show_interstitial) {
                activity?.let { scope.launch { viewModel.showInterstitial(it, isResumed) } }
            }
            Button(R.string.test_tools_show_video) {
                activity?.let { scope.launch { viewModel.showVideo(it, isResumed) } }
            }
            Button(R.string.test_tools_open_paywall) {
                // The paywall lies in the window of the activity, below this dialog.
                viewModel.openPaywall()
                onClose()
            }
            state.message?.let { Line(stringResource(it)) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = state.isOff, role = Role.Switch) { viewModel.setOff(it) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.test_tools_off),
                    modifier = Modifier.weight(1f),
                    color = AppTheme.colors.ink,
                    style = AppType.title,
                )
                AppSwitch(checked = state.isOff, onCheckedChange = null)
            }
        }
        Card {
            Title(R.string.test_tools_network)
            Line(stringResource(R.string.test_tools_network_note))
            (listOf(null) + AdNetworkId.entries).forEach { network ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Dimens.minTouchTarget)
                        .selectable(selected = state.network == network, role = Role.RadioButton) {
                            viewModel.pickNetwork(network)
                        }
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = state.network == network, onClick = null)
                    Text(stringResource(network.label()), color = AppTheme.colors.ink, style = AppType.label)
                }
            }
        }
        Card {
            Title(R.string.test_tools_steps)
            if (state.steps.isEmpty()) Line(stringResource(R.string.test_tools_no_steps))
            state.steps.groupBy { it.slot }.forEach { (slot, steps) ->
                Title(slot)
                steps.forEach { step ->
                    val status = when (val current = step.state) {
                        AdStepState.NotRequested -> stringResource(R.string.test_tools_not_requested)
                        AdStepState.Loading -> stringResource(R.string.test_tools_loading)
                        AdStepState.Ready -> stringResource(R.string.test_tools_ready)
                        is AdStepState.Error -> stringResource(R.string.test_tools_error, current.message)
                    }
                    Line(stringResource(R.string.test_tools_step, step.network.name, step.format.name, status))
                }
            }
        }
        Card {
            Title(R.string.test_tools_log)
            if (state.log.isEmpty()) Line(stringResource(R.string.test_tools_log_empty))
            state.log.forEach { Line(it) }
        }
        Card {
            Title(R.string.test_tools_remote_config)
            state.values.forEach { value ->
                val source = stringResource(
                    if (value.isRemote) R.string.test_tools_from_remote else R.string.test_tools_from_default,
                )
                Title(stringResource(R.string.test_tools_value, value.key, source))
                Line(value.value)
            }
        }
    }
}

/** The address of this install, for a test push. Never written to Logcat. */
@Composable
private fun PushToken() {
    val loading = stringResource(R.string.test_tools_token_loading)
    val failed = stringResource(R.string.test_tools_token_failed)
    var token by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf(loading) }
    LaunchedEffect(Unit) {
        FirebaseMessaging.getInstance().token.addOnCompleteListener {
            if (it.isSuccessful) token = it.result else status = failed
        }
    }
    token?.let { PushTokenRow(it) } ?: Line(status)
}

@Composable
internal fun PushTokenRow(token: String) {
    val context = LocalContext.current
    Line(token)
    Button(R.string.test_tools_token_copy) {
        context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("FCM token", token))
    }
}

@StringRes
private fun AdNetworkId?.label() = when (this) {
    null -> R.string.test_tools_remote
    AdNetworkId.ADMOB -> R.string.test_tools_admob
    AdNetworkId.PANGLE -> R.string.test_tools_pangle
    AdNetworkId.MINTEGRAL -> R.string.test_tools_mintegral
    AdNetworkId.UNITY -> R.string.test_tools_unity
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
private fun Title(@StringRes text: Int) = Title(stringResource(text))

@Composable
private fun Title(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        color = AppTheme.colors.ink,
        style = AppType.title,
    )
}

@Composable
private fun Line(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        color = AppTheme.colors.ink2,
        style = AppType.label,
    )
}

@Composable
private fun Button(@StringRes text: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = Dimens.minTouchTarget)) {
        Text(stringResource(text))
    }
}
