package com.hdt.habittracker.core.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.hdt.habittracker.core.ads.NativeSlot
import com.hdt.habittracker.core.ads.NativeStyle
import com.hdt.habittracker.core.config.NativeLayout
import com.hdt.habittracker.core.theme.AppTheme
import kotlin.math.roundToInt

/**
 * The native ad of section 3.12, at the very bottom of the screen: its cream goes on behind the
 * navigation bar. The frame has the height of the ad from the start, so that nothing jumps.
 */
@Composable
fun NativeAdSlot(slot: NativeSlot, layout: NativeLayout, modifier: Modifier = Modifier) {
    if (slot == NativeSlot.Hidden) return
    val colors = AppTheme.colors
    val screen = LocalWindowInfo.current.containerDpSize
    val mediaHeight = if (screen.height < 720.dp) 130.dp else (screen.width - 24.dp) * 9 / 16
    // As high as the view of AdMobNativeContent. Its texts grow with the font size.
    val height = when (layout) {
        NativeLayout.MEDIUM_MEDIA_LEFT -> 210.dp
        NativeLayout.MEDIUM_MEDIA_TOP -> with(LocalDensity.current) {
            // Padding, gaps and the button, then headline, advertiser and two lines of body.
            90.dp + mediaHeight + (14.sp.toDp() + 11.sp.toDp() + 12.sp.toDp() * 2) * 1.25f
        }
    }
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.adBg)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        HorizontalDivider(thickness = 2.dp, color = colors.adBorder)
        val frame = Modifier
            .fillMaxWidth()
            .height(height)
        if (slot is NativeSlot.Ready) {
            val style = NativeStyle(
                ink = colors.ink.toArgb(),
                ink2 = colors.ink2.toArgb(),
                background = colors.adBg.toArgb(),
                button = colors.brand.toArgb(),
                badge = colors.surface.toArgb(),
                badgeBorder = colors.adBorder.toArgb(),
                layout = layout,
                mediaHeight = mediaHeight.value.roundToInt(),
            )
            key(slot.content) {
                AndroidView(factory = { slot.content.view(it, style) }, modifier = frame)
            }
        } else {
            Placeholder(layout, mediaHeight, frame)
        }
    }
}

/** Faded gold blocks where the image, the texts and the button come. They stand still without animations. */
@Composable
private fun Placeholder(layout: NativeLayout, mediaHeight: Dp, modifier: Modifier = Modifier) {
    val alpha by rememberInfiniteTransition(label = "placeholder").animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "alpha",
    )
    Box(
        modifier
            .graphicsLayer { this.alpha = alpha }
            .padding(12.dp),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            when (layout) {
                NativeLayout.MEDIUM_MEDIA_LEFT ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Spacer(block().size(130.dp))
                        TextLines(Modifier.weight(1f))
                    }
                NativeLayout.MEDIUM_MEDIA_TOP -> {
                    TextLines()
                    Spacer(
                        block()
                            .fillMaxWidth()
                            .height(mediaHeight),
                    )
                }
            }
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(blockColor(), CircleShape),
            )
        }
    }
}

@Composable
private fun blockColor(): Color = AppTheme.colors.adBorder.copy(alpha = 0.16f)

@Composable
private fun block(): Modifier = Modifier.background(blockColor(), RoundedCornerShape(8.dp))

@Composable
private fun TextLines(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(
            block()
                .fillMaxWidth(0.7f)
                .height(16.dp),
        )
        Spacer(
            block()
                .fillMaxWidth()
                .height(12.dp),
        )
        Spacer(
            block()
                .fillMaxWidth(0.9f)
                .height(12.dp),
        )
    }
}
