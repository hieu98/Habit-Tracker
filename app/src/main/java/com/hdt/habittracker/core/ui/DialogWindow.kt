package com.hdt.habittracker.core.ui

import android.animation.ObjectAnimator
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.roundToInt

/**
 * Call inside the content of every dialog and sheet. They have a window and a theme of their own, so
 * neither the settings of MainActivity nor forceDarkAllowed in themes.xml reach them.
 */
@Composable
internal fun KeepDialogWindowLight() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    SideEffect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.decorView.isForceDarkAllowed = false
        }
    }
    val activity = LocalActivity.current ?: return
    DisposableEffect(window, activity) {
        val dim = window.attributes
        // Sheets draw their own scrim and do not dim.
        if (dim.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND == 0) return@DisposableEffect onDispose {}
        // Android draws white status bar icons over a dimming window that does not reach the status
        // bar, whatever the window asks for. So the activity gets the same scrim instead.
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        val behind = activity.window.decorView
        // Larger than any screen: after a rotation the activity has no size yet.
        val size = Short.MAX_VALUE.toInt()
        val scrim = ColorDrawable(Color.BLACK).apply { setBounds(0, 0, size, size) }
        val fadeIn = ObjectAnimator.ofInt(scrim, "alpha", 0, (dim.dimAmount * 255).roundToInt())
            .setDuration(behind.resources.getInteger(android.R.integer.config_shortAnimTime).toLong())
        behind.overlay.add(scrim)
        fadeIn.start()
        onDispose {
            fadeIn.cancel()
            behind.overlay.remove(scrim)
        }
    }
}
