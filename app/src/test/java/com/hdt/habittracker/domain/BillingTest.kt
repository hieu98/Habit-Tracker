package com.hdt.habittracker.domain

import java.util.Currency
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-MONETIZATION 5.1 and 1.1. */
@OptIn(ExperimentalCoroutinesApi::class)
class BillingTest {

    private fun product(id: String, micros: Long, period: PlanPeriod) =
        Product(id, micros, Currency.getInstance("USD"), period, trialDays = 0)

    private val yearly = product("plus_yearly", 29_990_000, PlanPeriod.YEAR)
    private val monthly = product("plus_monthly", 4_990_000, PlanPeriod.MONTH)
    private val weekly = product("plus_weekly", 2_990_000, PlanPeriod.WEEK)

    @Test
    fun `the default plans save 49 percent and cost 2_50 a month`() {
        assertEquals(49, yearly.savingPercent(listOf(yearly, monthly)))
        assertNull(monthly.savingPercent(listOf(yearly, monthly)))
        assertEquals("$2.50", formatPrice(yearly.monthlyPriceMicros(), yearly.currency))
    }

    @Test
    fun `one plan alone has no label`() {
        assertNull(yearly.savingPercent(listOf(yearly)))
    }

    @Test
    fun `a plan that is not cheaper has no label`() {
        val expensive = yearly.copy(priceMicros = 59_880_000)
        assertNull(expensive.savingPercent(listOf(expensive, monthly)))
        assertNull(expensive.copy(priceMicros = 70_000_000).savingPercent(listOf(monthly)))
    }

    @Test
    fun `with a weekly plan the monthly one has a label too`() {
        val onSale = listOf(yearly, monthly, weekly)
        assertEquals(61, monthly.savingPercent(onSale))
        // Against the next shorter one, not the shortest.
        assertEquals(49, yearly.savingPercent(onSale))
        assertNull(weekly.savingPercent(onSale))
    }

    private class SlowBilling(private val onConnect: suspend () -> Unit) : BillingRepository {
        override val plusStatus = flowOf<PlusStatus>(PlusStatus.Active("plus_yearly", java.time.LocalDate.EPOCH, null))
        override suspend fun connect(products: List<ProductOffer>) = onConnect()
        override suspend fun products() = ProductsResult.Unavailable
        override suspend fun buy(productId: String, offerId: String) = PurchaseResult.Cancelled
        override suspend fun restore() = false
        override suspend fun cancel() = Unit
    }

    @Test
    fun `connect gives up after 3 seconds`() = runTest {
        assertFalse(SlowBilling { awaitCancellation() }.connectWithin(emptyList()))
        assertEquals(3.seconds.inWholeMilliseconds, currentTime)
    }

    @Test
    fun `an error of connect is not passed on`() = runTest {
        assertFalse(SlowBilling { error("store is down") }.connectWithin(emptyList()))
        assertTrue(SlowBilling {}.connectWithin(emptyList()))
    }
}
