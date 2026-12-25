package com.hdt.habittracker.core.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.Dimens
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch

/** [habitName] is what a screen reader says, followed by the checked state. */
@Composable
fun CheckButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    habitName: String,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val background by animateColorAsState(if (checked) colors.brand else colors.surface, colorSpec)
    val border by animateColorAsState(if (checked) colors.brand else colors.line, colorSpec)
    val tint by animateColorAsState(if (checked) colors.onBrand else colors.ink3, colorSpec)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }

    Box(
        modifier = modifier
            .size(Dimens.minTouchTarget)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(AppShapes.control)
            .background(background)
            .border(2.dp, border, AppShapes.control)
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = { nowChecked ->
                    if (nowChecked) {
                        haptics.performHapticFeedback(checkInFeedback)
                        scope.launch { scale.bounce() }
                    }
                    onCheckedChange(nowChecked)
                },
            )
            .semantics { contentDescription = habitName },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            modifier = Modifier.size(Dimens.icon),
            tint = tint,
        )
    }
}

private val colorSpec = tween<Color>(durationMillis = 200)

/** Android 10 and older have no confirm effect and would stay silent. */
internal val checkInFeedback =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackType.Confirm
    } else {
        HapticFeedbackType.VirtualKey
    }

private suspend fun Animatable<Float, AnimationVector1D>.bounce() {
    // The scale is 0 when animations are turned off in the system settings.
    if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) return
    snapTo(0.9f)
    animateTo(1f, tween(durationMillis = 250, easing = EaseOutBack))
}

@AppPreviews
@Composable
private fun CheckButtonPreview() {
    PreviewStates {
        CheckButton(checked = false, onCheckedChange = {}, habitName = "Read 2 pages")
        CheckButton(checked = true, onCheckedChange = {}, habitName = "Read 2 pages")
    }
}
