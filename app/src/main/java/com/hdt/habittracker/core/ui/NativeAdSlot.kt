package com.hdt.habittracker.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.hdt.habittracker.core.ads.NativeSlot
import com.hdt.habittracker.core.ads.NativeStyle
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme

/** The frame has the height of the ad from the start, so that nothing jumps when it arrives. */
@Composable
fun NativeAdSlot(slot: NativeSlot, placeholder: Color, modifier: Modifier = Modifier) {
    if (slot == NativeSlot.Hidden) return
    val colors = AppTheme.colors
    val frame = modifier
        .fillMaxWidth()
        .height(200.dp)
    if (slot is NativeSlot.Ready) {
        val style = NativeStyle(
            ink = colors.ink.toArgb(),
            ink2 = colors.ink2.toArgb(),
            surface = colors.surface.toArgb(),
            button = colors.surface2.toArgb(),
        )
        key(slot.content) {
            AndroidView(factory = { slot.content.view(it, style) }, modifier = frame)
        }
    } else {
        Box(frame.background(placeholder, AppShapes.card))
    }
}
