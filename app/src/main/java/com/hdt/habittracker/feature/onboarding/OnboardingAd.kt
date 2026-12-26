package com.hdt.habittracker.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.core.ads.NativeSlot
import com.hdt.habittracker.core.config.NativeLayout
import com.hdt.habittracker.core.ui.NativeAdSlot
import kotlinx.coroutines.flow.StateFlow

/** What lies below the buttons of every step. Empty unless the activity provides an ad. */
val LocalOnboardingAd = staticCompositionLocalOf<@Composable () -> Unit> { {} }

const val ONBOARDING_AD_TAG = "onboarding_ad"

@Composable
fun OnboardingAd(
    slots: StateFlow<NativeSlot>,
    layout: NativeLayout = NativeLayout.MEDIUM_MEDIA_LEFT,
) {
    val slot by slots.collectAsStateWithLifecycle()
    NativeAdSlot(slot = slot, layout = layout, modifier = Modifier.testTag(ONBOARDING_AD_TAG))
}
