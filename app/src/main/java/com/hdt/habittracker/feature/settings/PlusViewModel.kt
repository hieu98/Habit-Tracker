package com.hdt.habittracker.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.paywall.Paywall
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.PaywallTrigger
import com.hdt.habittracker.domain.PlusPlan
import com.hdt.habittracker.domain.PlusStatus
import com.hdt.habittracker.domain.Product
import com.hdt.habittracker.domain.ProductOffer
import com.hdt.habittracker.domain.ProductsResult
import com.hdt.habittracker.domain.UserProperty
import com.hdt.habittracker.domain.connectWithin
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The first card of Settings. */
sealed interface PlusCard {
    /** Nothing to sell and nothing bought. Also while loading. */
    data object Hidden : PlusCard

    data object Offer : PlusCard

    /** [product] is null when the price is not available. [freeUntil] is null after the trial. */
    data class Active(
        val plan: PlusPlan,
        val product: Product?,
        val startedOn: LocalDate,
        val freeUntil: LocalDate?,
    ) : PlusCard
}

class PlusViewModel(
    private val billing: BillingRepository,
    private val config: ConfigRepository,
    private val paywall: Paywall,
    private val analytics: Analytics,
    private val clock: Clock,
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    val card: StateFlow<PlusCard> = billing.plusStatus
        .flatMapLatest { status ->
            when (status) {
                PlusStatus.Free -> paywall.isOnSale.map { if (it) PlusCard.Offer else PlusCard.Hidden }
                is PlusStatus.Active -> flow { emit(active(status)) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlusCard.Hidden)

    fun onGetPlus() {
        paywall.show(PaywallTrigger.SETTINGS)
    }

    fun onCancel() {
        viewModelScope.launch {
            billing.cancel()
            analytics.set(UserProperty.IsPlus(false))
        }
    }

    private suspend fun active(status: PlusStatus.Active): PlusCard {
        val plan = PlusPlan.entries.find { it.productId == status.productId } ?: return PlusCard.Hidden
        return PlusCard.Active(
            plan = plan,
            product = product(status.productId),
            startedOn = status.startedOn,
            freeUntil = status.trialEndsOn?.takeIf { LocalDate.now(clock) < it },
        )
    }

    private suspend fun product(productId: String): Product? {
        // The bought product may no longer be on sale.
        val offers = (config.current().products + ProductOffer(productId)).distinctBy { it.productId }
        if (!billing.connectWithin(offers)) return null
        val result = try {
            billing.products()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProductsResult.Unavailable
        }
        return (result as? ProductsResult.Loaded)?.products?.find { it.id == productId }
    }
}
