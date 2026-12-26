package com.hdt.habittracker.feature.nointernet

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.ui.AppDialog
import com.hdt.habittracker.core.ui.BigButton
import com.hdt.habittracker.core.ui.BigButtonStyle

/** Screen 32. It closes only when the network is back, so there is nothing to dismiss. */
@Composable
fun NoInternetDialog(onTryAgain: () -> Unit) {
    val context = LocalContext.current
    AppDialog(
        title = stringResource(R.string.offline_title),
        onDismiss = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        icon = {
            Box(
                Modifier
                    .size(56.dp)
                    .background(AppTheme.colors.iceSoft, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_wifi_off),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = AppTheme.colors.ink,
                )
            }
        },
    ) {
        val activity = LocalActivity.current
        BackHandler { activity?.moveTaskToBack(true) }
        Text(
            text = stringResource(R.string.offline_text),
            color = AppTheme.colors.ink2,
            textAlign = TextAlign.Center,
            style = AppType.body,
        )
        BigButton(text = stringResource(R.string.offline_retry), onClick = onTryAgain)
        BigButton(
            text = stringResource(R.string.offline_settings),
            onClick = { context.openNetworkSettings() },
            style = BigButtonStyle.SECONDARY,
        )
    }
}

private fun Context.openNetworkSettings() {
    val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Settings.Panel.ACTION_INTERNET_CONNECTIVITY
    } else {
        Settings.ACTION_WIFI_SETTINGS
    }
    try {
        startActivity(Intent(action))
    } catch (_: ActivityNotFoundException) {
        // A device without this screen: the dialog stays.
    }
}
