package com.hdt.habittracker.domain

import java.text.NumberFormat
import java.time.LocalDate
import java.util.Currency
import java.util.Locale
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull

enum class PlanPeriod(val perYear: Int) { YEAR(1), MONTH(12), WEEK(52) }

/** A product to sell. An empty [offerId] means no free trial. */
data class ProductOffer(val productId: String, val offerId: String = "")

data class Product(
    val id: String,
    val priceMicros: Long,
    val currency: Currency,
    val period: PlanPeriod,
    /** 0 for no free trial. */
    val trialDays: Int,
)

sealed interface ProductsResult {
    /** In the order of [BillingRepository.connect]. Never empty. */
    data class Loaded(val products: List<Product>) : ProductsResult
    data object Unavailable : ProductsResult
}

sealed interface PurchaseResult {
    data object Success : PurchaseResult

    /** The user closed the dialog. Not an error. */
    data object Cancelled : PurchaseResult
    data class Failed(val message: String) : PurchaseResult
}

sealed interface PlusStatus {
    data object Free : PlusStatus
    data class Active(val productId: String, val startedOn: LocalDate, val trialEndsOn: LocalDate?) : PlusStatus
}

interface BillingRepository {
    val plusStatus: Flow<PlusStatus>
    suspend fun connect(products: List<ProductOffer>)
    suspend fun products(): ProductsResult
    suspend fun buy(productId: String, offerId: String): PurchaseResult

    /** False when there is no purchase to restore. */
    suspend fun restore(): Boolean
    suspend fun cancel()
}

enum class CheckoutChoice { BUY, ERROR, CANCEL }

/** The dialog that stands in for the store. Only the mock needs it. */
interface MockCheckout {
    /** The product that the user is asked about, or null. */
    val pending: StateFlow<Product?>
    fun answer(choice: CheckoutChoice)
}

private val CONNECT_LIMIT = 3.seconds

/** False after an error or 3 seconds. The stored Plus status stays in both cases. */
suspend fun BillingRepository.connectWithin(products: List<ProductOffer>): Boolean = try {
    withTimeoutOrNull(CONNECT_LIMIT) { connect(products) } != null
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    false
}

/**
 * How much less a year costs than with the next shorter period in [onSale], rounded down. Null when
 * there is no such product or it is not cheaper.
 */
fun Product.savingPercent(onSale: List<Product>): Int? {
    val shorter = onSale.filter { it.period.perYear > period.perYear }.minByOrNull { it.period.perYear }
        ?: return null
    val otherYear = shorter.priceMicros * shorter.period.perYear
    val saved = otherYear - priceMicros * period.perYear
    if (saved <= 0) return null
    return (saved * 100 / otherYear).toInt().takeIf { it > 0 }
}

/** For the line below the yearly plan. */
fun Product.monthlyPriceMicros(): Long = priceMicros * period.perYear / PlanPeriod.MONTH.perYear

fun formatPrice(priceMicros: Long, currency: Currency, locale: Locale = Locale.US): String =
    NumberFormat.getCurrencyInstance(locale)
        .also { it.currency = currency }
        .format(priceMicros.toBigDecimal().movePointLeft(6))
