package com.hdt.habittracker.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType

enum class BigButtonStyle { PRIMARY, BRAND, SECONDARY, DANGER, TEXT }

@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: BigButtonStyle = BigButtonStyle.PRIMARY,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    val colors = AppTheme.colors
    val (container, content) = when (style) {
        BigButtonStyle.PRIMARY -> colors.cta to colors.onCta
        BigButtonStyle.BRAND -> colors.brand to colors.onBrand
        BigButtonStyle.SECONDARY -> colors.surface to colors.ink
        BigButtonStyle.DANGER -> colors.surface to colors.danger
        BigButtonStyle.TEXT -> Color.Transparent to colors.ink2
    }
    val outlined = style == BigButtonStyle.SECONDARY || style == BigButtonStyle.DANGER
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (style == BigButtonStyle.TEXT) 48.dp else 56.dp),
        enabled = enabled,
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = colors.surface2,
            disabledContentColor = colors.ink3,
        ),
        elevation = null,
        border = if (outlined) BorderStroke(2.dp, colors.line) else null,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        }
        Text(text = text, textAlign = TextAlign.Center, style = AppType.title)
    }
}

@AppPreviews
@Composable
private fun BigButtonPreview() {
    PreviewStates {
        BigButton(text = "Continue", onClick = {})
        BigButton(text = "I did it", onClick = {}, style = BigButtonStyle.BRAND)
        BigButton(text = "Discard changes", onClick = {}, style = BigButtonStyle.SECONDARY)
        BigButton(text = "Delete habit", onClick = {}, style = BigButtonStyle.DANGER)
        BigButton(text = "Pick at least 1 habit", onClick = {}, enabled = false)
        BigButton(text = "Not now", onClick = {}, style = BigButtonStyle.TEXT)
    }
}
