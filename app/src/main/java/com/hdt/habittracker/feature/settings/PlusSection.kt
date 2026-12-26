package com.hdt.habittracker.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.ui.BigButton
import com.hdt.habittracker.core.ui.BigButtonStyle
import com.hdt.habittracker.domain.PlusPlan
import com.hdt.habittracker.domain.formatPrice
import com.hdt.habittracker.feature.paywall.planName
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DateFormat = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

/** "Get Plus", or what was bought. Tapping the latter shows its details. */
@Composable
internal fun PlusSection(card: PlusCard, onGetPlus: () -> Unit, onCancel: () -> Unit) {
    val colors = AppTheme.colors
    when (card) {
        PlusCard.Hidden -> Unit
        PlusCard.Offer -> Header(
            title = stringResource(R.string.plus_get),
            text = stringResource(R.string.plus_get_text),
            modifier = Modifier
                .clip(AppShapes.card)
                .background(colors.brand)
                .clickable(role = Role.Button, onClick = onGetPlus),
            isOnBrand = true,
        )
        is PlusCard.Active -> {
            var isOpen by rememberSaveable { mutableStateOf(false) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.card)
                    .background(colors.surface),
            ) {
                Header(
                    title = stringResource(R.string.plus_have),
                    text = null,
                    modifier = Modifier.clickable(role = Role.Button) { isOpen = !isOpen },
                )
                if (isOpen) Details(card, onCancel)
            }
        }
    }
}

@Composable
private fun Header(title: String, text: String?, modifier: Modifier, isOnBrand: Boolean = false) {
    val color = if (isOnBrand) AppTheme.colors.onBrand else AppTheme.colors.ink
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_star),
            contentDescription = null,
            modifier = Modifier.size(Dimens.icon),
            tint = color,
        )
        Column(Modifier.weight(1f)) {
            Text(text = title, color = color, style = AppType.title)
            if (text != null) Text(text = text, color = color, style = AppType.label)
        }
    }
}

@Composable
private fun Details(card: PlusCard.Active, onCancel: () -> Unit) {
    val name = stringResource(
        when (card.plan) {
            PlusPlan.YEARLY -> R.string.paywall_plan_yearly
            PlusPlan.MONTHLY -> R.string.paywall_plan_monthly
            PlusPlan.WEEKLY -> R.string.paywall_plan_weekly
        },
    )
    val plan = card.product?.let { product ->
        val period = stringResource(
            when (card.plan) {
                PlusPlan.YEARLY -> R.string.paywall_period_year
                PlusPlan.MONTHLY -> R.string.paywall_period_month
                PlusPlan.WEEKLY -> R.string.paywall_period_week
            },
        )
        stringResource(R.string.plus_plan, name, formatPrice(product.priceMicros, product.currency), period)
    } ?: stringResource(R.string.plus_plan_no_price, name)
    Column(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
    ) {
        Line(plan)
        Line(stringResource(R.string.plus_started, card.startedOn.format()))
        card.freeUntil?.let { Line(stringResource(R.string.plus_free_until, it.format())) }
        BigButton(text = stringResource(R.string.plus_cancel), onClick = onCancel, style = BigButtonStyle.TEXT)
    }
}

@Composable
private fun Line(text: String) {
    Text(text = text, color = AppTheme.colors.ink2, style = AppType.body)
}

private fun LocalDate.format(): String = format(DateFormat)
