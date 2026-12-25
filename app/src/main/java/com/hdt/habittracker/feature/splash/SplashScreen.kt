package com.hdt.habittracker.feature.splash

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.DayBead
import com.hdt.habittracker.core.ui.DayState
import com.hdt.habittracker.core.ui.link
import java.time.DayOfWeek
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

/** Loading takes a few milliseconds. Without this the screen would only flash. */
private const val BAR_MILLIS = 3_000

/** With animations turned off in the system the bar would end at once, and the splash with it. */
private object RealTime : MotionDurationScale {
    override val scaleFactor = 1f
}

private val beads = listOf(DayState.DONE, DayState.DONE, DayState.FREEZE, DayState.DONE)

@Composable
fun SplashScreen(
    onLoaded: (onboardingDone: Boolean) -> Unit,
    viewModel: SplashViewModel = koinViewModel(),
) {
    val isOnboardingDone by viewModel.isOnboardingDone.collectAsStateWithLifecycle()
    val currentOnLoaded by rememberUpdatedState(onLoaded)
    val progress = remember { Animatable(0f) }
    LaunchedEffect(isOnboardingDone) {
        val done = isOnboardingDone ?: return@LaunchedEffect
        withContext(RealTime) { progress.animateTo(1f, tween(BAR_MILLIS, easing = LinearEasing)) }
        currentOnLoaded(done)
    }
    DarkSystemBarIcons()
    SplashContent(progress = { progress.value })
}

/** The background is yellow in the dark theme too, where the icons are white. */
@Composable
private fun DarkSystemBarIcons() {
    val window = LocalActivity.current?.window ?: return
    // The theme is the second key: the stored one arrives during the splash, and MainActivity then
    // sets the icons for it.
    DisposableEffect(window, AppTheme.colors) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val originalStatusBars = controller.isAppearanceLightStatusBars
        val originalNavigationBars = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true
        onDispose {
            controller.isAppearanceLightStatusBars = originalStatusBars
            controller.isAppearanceLightNavigationBars = originalNavigationBars
        }
    }
}

@Composable
internal fun SplashContent(progress: () -> Float) {
    val colors = AppTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.brand)
            .safeDrawingPadding()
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
    HabitTrackerTheme { SplashContent(progress = { 0.6f }) }
}
