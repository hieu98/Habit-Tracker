package com.hdt.habittracker.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.core.ads.NativeSlot
import com.hdt.habittracker.core.ads.NativeStyle
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.Dimens
import kotlinx.coroutines.flow.StateFlow

/** What lies below the buttons of every step. Empty unless the activity provides an ad. */
val LocalOnboardingAd = staticCompositionLocalOf<@Composable () -> Unit> { {} }

const val ONBOARDING_AD_TAG = "onboarding_ad"

/** The frame has the height of the ad from the start, so that nothing jumps when it arrives. */
@Composable
fun OnboardingAd(slots: StateFlow<NativeSlot>) {
    val slot by slots.collectAsStateWithLifecycle()
    val current = slot
    if (current == NativeSlot.Hidden) return
    val colors = AppTheme.colors
    val frame = Modifier
        .padding(bottom = Dimens.rowSpacing)
        .fillMaxWidth()
        .height(200.dp)
        .testTag(ONBOARDING_AD_TAG)
    if (current is NativeSlot.Ready) {
        val style = NativeStyle(
            ink = colors.ink.toArgb(),
            ink2 = colors.ink2.toArgb(),
            surface = colors.surface.toArgb(),
            button = colors.surface2.toArgb(),
        )
        key(current.content) {
            AndroidView(factory = { current.content.view(it, style) }, modifier = frame)
        }
    } else {
        Box(frame.background(colors.surface2, AppShapes.card))
    }
}
