package com.hdt.habittracker.feature.onboarding

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.core.ads.NativeSlot
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.ui.NativeAdSlot
import kotlinx.coroutines.flow.StateFlow

/** What lies below the buttons of every step. Empty unless the activity provides an ad. */
val LocalOnboardingAd = staticCompositionLocalOf<@Composable () -> Unit> { {} }

const val ONBOARDING_AD_TAG = "onboarding_ad"

@Composable
fun OnboardingAd(slots: StateFlow<NativeSlot>) {
    val slot by slots.collectAsStateWithLifecycle()
    NativeAdSlot(
        slot = slot,
        placeholder = AppTheme.colors.surface2,
        modifier = Modifier
            .padding(bottom = Dimens.rowSpacing)
            .testTag(ONBOARDING_AD_TAG),
    )
}
