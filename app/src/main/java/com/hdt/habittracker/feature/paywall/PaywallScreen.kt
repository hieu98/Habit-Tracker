package com.hdt.habittracker.feature.paywall

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppShapes
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.theme.Dimens
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.core.ui.AppPreviews
import com.hdt.habittracker.core.ui.BigButton
import com.hdt.habittracker.core.ui.BigButtonStyle
import com.hdt.habittracker.core.ui.DayState
import com.hdt.habittracker.core.ui.StreakDay
import com.hdt.habittracker.core.ui.StreakThread
import com.hdt.habittracker.core.ui.openPrivacyPolicy
import com.hdt.habittracker.domain.PaywallTrigger
import com.hdt.habittracker.domain.PlanPeriod
import com.hdt.habittracker.domain.Product
import com.hdt.habittracker.domain.ProductsResult
import com.hdt.habittracker.domain.formatPrice
import com.hdt.habittracker.domain.monthlyPriceMicros
import com.hdt.habittracker.domain.savingPercent
import java.time.LocalDate
import java.util.Currency
import org.koin.androidx.compose.koinViewModel

/** Screen 22. */
@Composable
fun PaywallScreen(viewModel: PaywallViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // The screen below may still have the keyboard open.
    LaunchedEffect(Unit) {
        focus.clearFocus()
        keyboard?.hide()
    }
    BackHandler(onBack = viewModel::onClose)
    PaywallContent(
        uiState = uiState,
        onClose = viewModel::onClose,
        onSelect = viewModel::onSelect,
        onBuy = viewModel::onBuy,
        onRetry = viewModel::load,
        onRestore = viewModel::onRestore,
        onPrivacyPolicy = { context.openPrivacyPolicy() },
    )
}

/** The buy button and what it costs stay at the bottom, the rest scrolls when it has to. */
@Composable
internal fun PaywallContent(
    uiState: PaywallUiState,
    onClose: () -> Unit,
    onSelect: (String) -> Unit,
    onBuy: () -> Unit,
    onRetry: () -> Unit,
    onRestore: () -> Unit,
    onPrivacyPolicy: () -> Unit,
) {
    val colors = AppTheme.colors
    Surface(modifier = Modifier.fillMaxSize(), color = colors.bg, contentColor = colors.ink) {
        Column(Modifier.safeDrawingPadding()) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .padding(start = Dimens.screenPadding - 12.dp)
                    .size(Dimens.minTouchTarget),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_x),
                    contentDescription = stringResource(R.string.paywall_close),
                    tint = colors.ink,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.screenPadding, vertical = Dimens.rowSpacing),
                verticalArrangement = Arrangement.spacedBy(Dimens.blockSpacing),
            ) {
                Picture()
                Title(uiState)
                Benefits()
                Plans(uiState, onSelect, onRetry)
            }
            Footer(uiState, onBuy, onRestore, onPrivacyPolicy)
        }
    }
}

/** Decoration. The thread is on a surface of its own, a done bead has the color of the card. */
@Composable
private fun Picture() {
    // Only the letters of the days come from these dates.
    val sunday = LocalDate.of(2027, 1, 3)
    val days = List(7) {
        StreakDay(sunday.plusDays(it.toLong()), if (it == 3) DayState.FREEZE else DayState.DONE)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(AppTheme.colors.brand)
            .padding(24.dp)
            .clearAndSetSemantics {},
    ) {
        StreakThread(
            days = days,
            today = days.last().date,
            modifier = Modifier
                .clip(AppShapes.card)
                .background(AppTheme.colors.surface)
                .padding(horizontal = 4.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun Title(uiState: PaywallUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing)) {
        Text(
            text = stringResource(
                when (uiState.trigger) {
                    PaywallTrigger.HABIT_LIMIT -> R.string.paywall_title_limit
                    PaywallTrigger.FREEZE -> R.string.paywall_title_freeze
                    PaywallTrigger.ONBOARDING, PaywallTrigger.SETTINGS -> R.string.paywall_title
                },
            ),
            modifier = Modifier.semantics { heading() },
            color = AppTheme.colors.ink,
            style = AppType.heading1,
        )
        if (uiState.trigger == PaywallTrigger.HABIT_LIMIT && uiState.habitLimit > 0) {
            Text(
                text = if (uiState.habitLimit == 1) {
                    stringResource(R.string.paywall_limit_one)
                } else {
                    stringResource(R.string.paywall_limit_other, uiState.habitLimit)
                },
                color = AppTheme.colors.ink2,
                style = AppType.body,
            )
        }
    }
}

@Composable
private fun Benefits() {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing)) {
        Benefit(R.drawable.ic_ban, R.string.paywall_benefit_ads)
        Benefit(R.drawable.ic_infinity, R.string.paywall_benefit_habits)
        Benefit(R.drawable.ic_snowflake, R.string.paywall_benefit_freezes)
    }
}

@Composable
private fun Benefit(@DrawableRes icon: Int, @StringRes text: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(AppTheme.colors.iceSoft, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(Dimens.icon),
                tint = AppTheme.colors.onIce,
            )
        }
        Text(text = stringResource(text), color = AppTheme.colors.ink, style = AppType.title)
    }
}

@Composable
private fun Plans(uiState: PaywallUiState, onSelect: (String) -> Unit, onRetry: () -> Unit) {
    when (val result = uiState.products) {
        null -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppTheme.colors.ink)
        }
        ProductsResult.Unavailable -> Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
        ) {
            Text(
                text = stringResource(R.string.paywall_no_prices),
                modifier = Modifier.fillMaxWidth(),
                color = AppTheme.colors.ink2,
                textAlign = TextAlign.Center,
                style = AppType.body,
            )
            BigButton(
                text = stringResource(R.string.paywall_retry),
                onClick = onRetry,
                style = BigButtonStyle.SECONDARY,
            )
        }
        is ProductsResult.Loaded -> Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
        ) {
            result.products.forEach { product ->
                PlanCard(
                    product = product,
                    saving = product.savingPercent(result.products),
                    isSelected = product.id == uiState.selectedId,
                    onClick = { onSelect(product.id) },
                )
            }
        }
    }
}

@Composable
private fun PlanCard(product: Product, saving: Int?, isSelected: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val border = if (isSelected) BorderStroke(2.5.dp, colors.ink) else BorderStroke(2.dp, colors.line)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(colors.surface)
            .border(border, AppShapes.card)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSelected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    modifier = Modifier.size(Dimens.icon),
                    tint = colors.ink,
                )
            }
            Text(
                text = stringResource(product.period.planName),
                modifier = Modifier.weight(1f),
                color = colors.ink,
                style = AppType.title,
            )
            Text(
                text = formatPrice(product.priceMicros, product.currency),
                color = colors.ink,
                style = AppType.title,
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when (product.period) {
                    PlanPeriod.YEAR -> stringResource(
                        R.string.paywall_per_month,
                        formatPrice(product.monthlyPriceMicros(), product.currency),
                    )
                    PlanPeriod.MONTH -> stringResource(R.string.paywall_billed_monthly)
                    PlanPeriod.WEEK -> stringResource(R.string.paywall_billed_weekly)
                },
                color = colors.ink2,
                style = AppType.label,
            )
            if (saving != null) {
                Text(
                    text = stringResource(R.string.paywall_save, saving),
                    modifier = Modifier
                        .background(colors.brand, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    color = colors.onBrand,
                    style = AppType.label,
                )
            }
        }
    }
}

@Composable
private fun Footer(
    uiState: PaywallUiState,
    onBuy: () -> Unit,
    onRestore: () -> Unit,
    onPrivacyPolicy: () -> Unit,
) {
    val colors = AppTheme.colors
    val product = uiState.selected
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.screenPadding)
            .padding(top = Dimens.rowSpacing, bottom = Dimens.blockSpacing),
        verticalArrangement = Arrangement.spacedBy(Dimens.rowSpacing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        uiState.message?.let { message ->
            Text(
                text = stringResource(
                    when (message) {
                        PaywallMessage.PURCHASE_FAILED -> R.string.paywall_purchase_failed
                        PaywallMessage.NOTHING_TO_RESTORE -> R.string.paywall_nothing_to_restore
                    },
                ),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.ink,
                textAlign = TextAlign.Center,
                style = AppType.label,
            )
        }
        BigButton(
            text = if (product != null && product.trialDays > 0) {
                stringResource(R.string.paywall_try_free, product.trialDays)
            } else {
                stringResource(R.string.paywall_continue)
            },
            onClick = onBuy,
            style = BigButtonStyle.BRAND,
            enabled = product != null,
        )
        if (product != null) {
            Text(
                text = terms(product),
                color = colors.ink2,
                textAlign = TextAlign.Center,
                style = AppType.caption,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.Center) {
            FooterLink(R.string.paywall_restore, onRestore)
            FooterLink(R.string.settings_privacy, onPrivacyPolicy)
        }
    }
}

@Composable
private fun terms(product: Product): String {
    val price = formatPrice(product.priceMicros, product.currency)
    val period = stringResource(
        when (product.period) {
            PlanPeriod.YEAR -> R.string.paywall_period_year
            PlanPeriod.MONTH -> R.string.paywall_period_month
            PlanPeriod.WEEK -> R.string.paywall_period_week
        },
    )
    return if (product.trialDays > 0) {
        stringResource(R.string.paywall_terms_trial, product.trialDays, price, period)
    } else {
        stringResource(R.string.paywall_terms, price, period)
    }
}

@Composable
private fun FooterLink(@StringRes text: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = Dimens.minTouchTarget)) {
        Text(text = stringResource(text), color = AppTheme.colors.ink2, style = AppType.label)
    }
}

@get:StringRes
internal val PlanPeriod.planName: Int
    get() = when (this) {
        PlanPeriod.YEAR -> R.string.paywall_plan_yearly
        PlanPeriod.MONTH -> R.string.paywall_plan_monthly
        PlanPeriod.WEEK -> R.string.paywall_plan_weekly
    }

@AppPreviews
@Composable
private fun PaywallPreview() {
    val usd = Currency.getInstance("USD")
    val products = listOf(
        Product("plus_yearly", 29_990_000, usd, PlanPeriod.YEAR, trialDays = 7),
        Product("plus_monthly", 4_990_000, usd, PlanPeriod.MONTH, trialDays = 0),
    )
    HabitTrackerTheme {
        PaywallContent(
            uiState = PaywallUiState(
                trigger = PaywallTrigger.HABIT_LIMIT,
                habitLimit = 5,
                products = ProductsResult.Loaded(products),
                selectedId = "plus_yearly",
            ),
            onClose = {},
            onSelect = {},
            onBuy = {},
            onRetry = {},
            onRestore = {},
            onPrivacyPolicy = {},
        )
    }
}
