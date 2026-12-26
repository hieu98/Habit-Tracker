package com.hdt.habittracker.feature.splash

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.R
import com.hdt.habittracker.core.ads.NativeSlot
import com.hdt.habittracker.core.config.NativeLayout
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.DayBead
import com.hdt.habittracker.core.ui.DayState
import com.hdt.habittracker.core.ui.NativeAdSlot
import com.hdt.habittracker.core.ui.link
import java.time.DayOfWeek
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

private val beads = listOf(DayState.DONE, DayState.DONE, DayState.FREEZE, DayState.DONE)

const val SPLASH_AD_TAG = "splash_ad"

@Composable
fun SplashScreen(
    onLoaded: (onboardingDone: Boolean) -> Unit,
    noMonetization: Boolean? = null,
    isNewStart: Boolean = true,
    viewModel: SplashViewModel = koinViewModel { parametersOf(noMonetization, isNewStart) },
) {
    val currentOnLoaded by rememberUpdatedState(onLoaded)
    val activity = checkNotNull(LocalActivity.current)
    var elapsedMillis by rememberSaveable { mutableLongStateOf(0) }
    LifecycleResumeEffect(viewModel) {
        viewModel.onResumedChange(true)
        onPauseOrDispose {
            if (!activity.isChangingConfigurations) viewModel.onResumedChange(false)
        }
    }
    LaunchedEffect(viewModel) {
        // Not an animation: that would end at once with animations turned off in the system.
        suspend fun fillBar() {
            var last = withFrameMillis { it }
            while (elapsedMillis < viewModel.barMillis) {
                withFrameMillis {
                    if (!viewModel.isPaused) elapsedMillis += it - last
                    last = it
                }
            }
        }
        val bar = launch { fillBar() }
        // The heavy work starts only when the first frame is on the screen.
        repeat(2) { withFrameMillis {} }
        // Read before the ad is there: Compose stops drawing soon after the ad covers the activity.
        val isOnboardingDone = async { viewModel.isOnboardingDone.filterNotNull().first() }
        viewModel.showAd(activity)
        val onboardingDone = isOnboardingDone.await()
        if (!viewModel.isOnline) {
            bar.join()
            // The config can ask for more time than the default.
            fillBar()
        }
        bar.cancel()
        currentOnLoaded(onboardingDone)
        viewModel.onLeft()
    }
    val mayShowAd by viewModel.mayShowAd.collectAsStateWithLifecycle()
    val nativeAd by viewModel.nativeAd.collectAsStateWithLifecycle()
    val nativeLayout by viewModel.nativeLayout.collectAsStateWithLifecycle()
    SplashContent(
        progress = { (elapsedMillis.toFloat() / viewModel.barMillis.coerceAtLeast(1)).coerceAtMost(1f) },
        mayShowAd = mayShowAd,
        nativeAd = nativeAd,
        nativeLayout = nativeLayout,
    )
}

@Composable
internal fun SplashContent(
    progress: () -> Float,
    mayShowAd: Boolean,
    nativeAd: NativeSlot = NativeSlot.Hidden,
    nativeLayout: NativeLayout = NativeLayout.MEDIUM_MEDIA_TOP,
) {
    val colors = AppTheme.colors
    val hasNative = nativeAd != NativeSlot.Hidden
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.brand)
            // The ad reaches the bottom edge and keeps clear of the navigation bar by itself.
            .windowInsetsPadding(
                if (hasNative) {
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                } else {
                    WindowInsets.safeDrawing
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // In what is left above the line and the ad, so that nothing lies on it.
        Logo(progress, Modifier.weight(1f))
        if (mayShowAd) {
            Text(
                text = stringResource(R.string.splash_ad_notice),
                modifier = Modifier
                    .padding(horizontal = Dimens.screenPadding)
                    .padding(bottom = if (hasNative) 12.dp else 24.dp),
                color = colors.onBrand,
                textAlign = TextAlign.Center,
                style = AppType.caption,
            )
        }
        NativeAdSlot(
            slot = nativeAd,
            layout = nativeLayout,
            modifier = Modifier.testTag(SPLASH_AD_TAG),
        )
    }
}

@Composable
private fun Logo(progress: () -> Float, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(Dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BeadThread()
        Text(
            text = stringResource(R.string.app_name),
            color = colors.onBrand,
            textAlign = TextAlign.Center,
            style = AppType.heading1,
        )
        Text(
            text = stringResource(R.string.splash_tagline),
            color = colors.onBrand,
            textAlign = TextAlign.Center,
            style = AppType.body,
        )
        Spacer(
            Modifier
                .padding(top = Dimens.blockSpacing)
                .width(120.dp)
                .height(8.dp)
                .clip(CircleShape)
                .background(colors.onBrand.copy(alpha = 0.16f))
                .drawBehind {
                    drawRoundRect(
                        color = colors.onBrand,
                        size = size.copy(width = size.width * progress()),
                        cornerRadius = CornerRadius(size.height / 2),
                    )
                },
        )
    }
}

/** Decoration. On a surface of its own, because a done bead has the color of the background. */
@Composable
private fun BeadThread() {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .background(colors.surface, CircleShape)
            .padding(12.dp)
            .clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        beads.forEachIndexed { index, state ->
            if (index > 0) {
                Spacer(
                    Modifier
                        .width(16.dp)
                        .height(5.dp)
                        .background(colors.link(beads[index - 1], state)),
                )
            }
            DayBead(state = state, dayOfWeek = DayOfWeek.MONDAY)
        }
    }
}

@AppPreviews
@Composable
private fun SplashPreview() {
    HabitTrackerTheme { SplashContent(progress = { 0.6f }, mayShowAd = true) }
}
