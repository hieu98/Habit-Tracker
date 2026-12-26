package com.hdt.habittracker.feature.paywall

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.paywall.Paywall
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.PaywallTrigger
import com.hdt.habittracker.domain.PlusPlan
import com.hdt.habittracker.domain.Product
import com.hdt.habittracker.domain.ProductsResult
import com.hdt.habittracker.domain.PurchaseFailReason
import com.hdt.habittracker.domain.PurchaseResult
import com.hdt.habittracker.domain.UserProperty
import com.hdt.habittracker.domain.connectWithin
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PaywallMessage { PURCHASE_FAILED, NOTHING_TO_RESTORE }

data class PaywallUiState(
    val trigger: PaywallTrigger,
    val habitLimit: Int = 0,
    /** Null while loading. */
    val products: ProductsResult? = null,
    val selectedId: String? = null,
    val message: PaywallMessage? = null,
) {
    val selected: Product?
        get() = (products as? ProductsResult.Loaded)?.products?.find { it.id == selectedId }
}

/** One per opening of the paywall. */
class PaywallViewModel(
    private val paywall: Paywall,
    private val config: ConfigRepository,
    private val billing: BillingRepository,
    private val analytics: Analytics,
    private val timeSource: TimeSource,
) : ViewModel() {

    private val request = checkNotNull(paywall.current.value) { "The paywall is not open" }
    private val openedAt = timeSource.markNow()

    private val _uiState = MutableStateFlow(PaywallUiState(request.trigger))
    val uiState: StateFlow<PaywallUiState> = _uiState.asStateFlow()

    private var isLoading = false
    private var isBuying = false
    private var isClosed = false

    init {
        viewModelScope.launch {
            val products = config.current().products
            val plans = products.mapNotNull { plan(it.productId) }
            analytics.log(AnalyticsEvent.PaywallView(request.trigger, plans))
        }
        load()
    }

    /** Also for "Try again". */
    fun load() {
        if (isLoading) return
        isLoading = true
        _uiState.update { it.copy(products = null) }
        viewModelScope.launch {
            val current = config.current()
            _uiState.update { it.copy(habitLimit = current.freeHabitLimit) }
            val result = if (billing.connectWithin(current.products)) products() else ProductsResult.Unavailable
            val loaded = (result as? ProductsResult.Loaded)?.products
            _uiState.update { state ->
                state.copy(
                    products = result,
                    selectedId = state.selectedId?.takeIf { id -> loaded?.any { it.id == id } == true }
                        ?: loaded?.first()?.id,
                )
            }
            isLoading = false
        }
    }

    fun onSelect(productId: String) = _uiState.update { it.copy(selectedId = productId, message = null) }

    fun onBuy() {
        val product = _uiState.value.selected ?: return
        val plan = plan(product.id) ?: return
        // A second tap before the dialog is on the screen.
        if (isBuying) return
        isBuying = true
        val hasTrial = product.trialDays > 0
        analytics.log(AnalyticsEvent.PurchaseStart(plan, hasTrial, request.trigger))
        _uiState.update { it.copy(message = null) }
        viewModelScope.launch {
            val offerId = config.current().products.find { it.productId == product.id }?.offerId.orEmpty()
            when (buy(product.id, offerId)) {
                PurchaseResult.Success -> {
                    analytics.log(
                        AnalyticsEvent.PurchaseMock(
                            plan = plan,
                            hasTrial = hasTrial,
                            trigger = request.trigger,
                            value = product.priceMicros / 1_000_000.0,
                            currency = product.currency,
                        ),
                    )
                    finishWithPlus()
                }
                PurchaseResult.Cancelled -> fail(plan, PurchaseFailReason.CANCELLED)
                is PurchaseResult.Failed -> {
                    fail(plan, PurchaseFailReason.ERROR)
                    _uiState.update { it.copy(message = PaywallMessage.PURCHASE_FAILED) }
                }
            }
            isBuying = false
        }
    }

    fun onRestore() {
        viewModelScope.launch {
            if (billing.restore()) {
                finishWithPlus()
            } else {
                _uiState.update { it.copy(message = PaywallMessage.NOTHING_TO_RESTORE) }
            }
        }
    }

    /** The X button and back. */
    fun onClose() {
        if (isClosed) return
        isClosed = true
        analytics.log(AnalyticsEvent.PaywallClose(request.trigger, openedAt.elapsedNow().inWholeSeconds))
        paywall.close(request, bought = false)
    }

    private fun finishWithPlus() {
        isClosed = true
        analytics.set(UserProperty.IsPlus(true))
        paywall.close(request, bought = true)
    }

    private fun fail(plan: PlusPlan, reason: PurchaseFailReason) =
        analytics.log(AnalyticsEvent.PurchaseFail(plan, request.trigger, reason))

    private suspend fun products(): ProductsResult = try {
        billing.products()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ProductsResult.Unavailable
    }

    private suspend fun buy(productId: String, offerId: String): PurchaseResult = try {
        billing.buy(productId, offerId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        PurchaseResult.Failed(e.message.orEmpty())
    }

    private fun plan(productId: String) = PlusPlan.entries.find { it.productId == productId }
}
