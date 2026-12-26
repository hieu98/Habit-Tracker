package com.hdt.habittracker.feature.paywall

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hdt.habittracker.R
import com.hdt.habittracker.core.theme.AppTheme
import com.hdt.habittracker.core.theme.AppType
import com.hdt.habittracker.core.ui.AppDialog
import com.hdt.habittracker.core.ui.BigButton
import com.hdt.habittracker.core.ui.BigButtonStyle
import com.hdt.habittracker.domain.CheckoutChoice
import com.hdt.habittracker.domain.MockCheckout
import com.hdt.habittracker.domain.PlanPeriod
import com.hdt.habittracker.domain.formatPrice

/** Screen 30. Not drawn like the dialog of Google Play on purpose. */
@Composable
fun MockPurchaseDialog(checkout: MockCheckout) {
    val pending by checkout.pending.collectAsStateWithLifecycle()
    val product = pending ?: return
    val plan = when (product.period) {
        PlanPeriod.YEAR -> R.string.purchase_yearly
        PlanPeriod.MONTH -> R.string.purchase_monthly
        PlanPeriod.WEEK -> R.string.purchase_weekly
    }
    AppDialog(
        title = stringResource(R.string.purchase_title),
        onDismiss = { checkout.answer(CheckoutChoice.CANCEL) },
    ) {
        for (text in listOf(
            stringResource(R.string.purchase_demo),
            stringResource(plan, formatPrice(product.priceMicros, product.currency)),
        )) {
            Text(text = text, color = AppTheme.colors.ink2, textAlign = TextAlign.Center, style = AppType.body)
        }
        BigButton(
            text = stringResource(R.string.purchase_buy),
            onClick = { checkout.answer(CheckoutChoice.BUY) },
        )
        BigButton(
            text = stringResource(R.string.purchase_error),
            onClick = { checkout.answer(CheckoutChoice.ERROR) },
            style = BigButtonStyle.SECONDARY,
        )
        BigButton(
            text = stringResource(R.string.purchase_cancel),
            onClick = { checkout.answer(CheckoutChoice.CANCEL) },
            style = BigButtonStyle.TEXT,
        )
    }
}
