package com.hdt.habittracker.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.CheckoutChoice
import com.hdt.habittracker.domain.MockCheckout
import com.hdt.habittracker.domain.PlanPeriod
import com.hdt.habittracker.domain.PlusPlan
import com.hdt.habittracker.domain.PlusStatus
import com.hdt.habittracker.domain.Product
import com.hdt.habittracker.domain.ProductOffer
import com.hdt.habittracker.domain.ProductsResult
import com.hdt.habittracker.domain.PurchaseResult
import com.hdt.habittracker.domain.TRIAL_7_DAYS
import java.time.Clock
import java.time.LocalDate
import java.util.Currency
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val ProductKey = stringPreferencesKey("plus_product_id")
private val StartedOnKey = stringPreferencesKey("plus_started_on")
private val TrialEndsOnKey = stringPreferencesKey("plus_trial_ends_on")

/** A store that charges nothing. [scope] has to live as long as the process. */
class MockBillingRepository(
    private val dataStore: DataStore<Preferences>,
    private val clock: Clock,
    private val scope: CoroutineScope,
) : BillingRepository, MockCheckout {

    private var onSale = emptyList<ProductOffer>()
    private var purchase: Deferred<PurchaseResult>? = null
    private var choice = CompletableDeferred<CheckoutChoice>()

    private val asked = MutableStateFlow<Product?>(null)
    override val pending: StateFlow<Product?> = asked.asStateFlow()

    override val plusStatus = dataStore.data.map { it.plusStatus() }.distinctUntilChanged()

    override suspend fun connect(products: List<ProductOffer>) {
        onSale = products
    }

    override suspend fun products(): ProductsResult {
        val products = onSale.mapNotNull { product(it.productId, it.offerId) }
        return if (products.isEmpty()) ProductsResult.Unavailable else ProductsResult.Loaded(products)
    }

    /** A second call while the dialog is open gets the result of the first one. */
    override suspend fun buy(productId: String, offerId: String): PurchaseResult {
        val product = product(productId, offerId) ?: return PurchaseResult.Failed("Unknown product $productId")
        val running = synchronized(this) {
            purchase?.takeIf { it.isActive } ?: run {
                choice = CompletableDeferred()
                asked.value = product
                // Not in the scope of the caller: a purchase is stored after the user left the screen.
                scope.async { checkOut(product) }.also { purchase = it }
            }
        }
        return running.await()
    }

    override fun answer(choice: CheckoutChoice) {
        this.choice.complete(choice)
    }

    private suspend fun checkOut(product: Product): PurchaseResult {
        val answer = choice.await()
        asked.value = null
        return when (answer) {
            CheckoutChoice.CANCEL -> PurchaseResult.Cancelled
            CheckoutChoice.ERROR -> PurchaseResult.Failed("Simulated error")
            CheckoutChoice.BUY -> {
                val today = LocalDate.now(clock)
                dataStore.edit {
                    it[ProductKey] = product.id
                    it[StartedOnKey] = today.toString()
                    if (product.trialDays > 0) {
                        it[TrialEndsOnKey] = today.plusDays(product.trialDays.toLong()).toString()
                    } else {
                        it.remove(TrialEndsOnKey)
                    }
                }
                PurchaseResult.Success
            }
        }
    }

    // The purchases of the mock store are what is stored on this phone.
    override suspend fun restore() = plusStatus.first() is PlusStatus.Active

    override suspend fun cancel() {
        dataStore.edit {
            it.remove(ProductKey)
            it.remove(StartedOnKey)
            it.remove(TrialEndsOnKey)
        }
    }

    private fun product(productId: String, offerId: String): Product? {
        val plan = PlusPlan.entries.find { it.productId == productId } ?: return null
        val (priceMicros, period) = when (plan) {
            PlusPlan.YEARLY -> 29_990_000L to PlanPeriod.YEAR
            PlusPlan.MONTHLY -> 4_990_000L to PlanPeriod.MONTH
            PlusPlan.WEEKLY -> 2_990_000L to PlanPeriod.WEEK
        }
        val trialDays = if (offerId == TRIAL_7_DAYS && offerId in plan.offerIds) 7 else 0
        return Product(productId, priceMicros, Currency.getInstance("USD"), period, trialDays)
    }

    private fun Preferences.plusStatus(): PlusStatus {
        val productId = this[ProductKey] ?: return PlusStatus.Free
        val startedOn = this[StartedOnKey] ?: return PlusStatus.Free
        return PlusStatus.Active(productId, LocalDate.parse(startedOn), this[TrialEndsOnKey]?.let(LocalDate::parse))
    }
}
