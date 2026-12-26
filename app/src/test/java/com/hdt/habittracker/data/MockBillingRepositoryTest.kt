package com.hdt.habittracker.data

import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.domain.CheckoutChoice
import com.hdt.habittracker.domain.PlusStatus
import com.hdt.habittracker.domain.ProductOffer
import com.hdt.habittracker.domain.ProductsResult
import com.hdt.habittracker.domain.PurchaseResult
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-MONETIZATION 5.3. */
@OptIn(ExperimentalCoroutinesApi::class)
class MockBillingRepositoryTest {

    private val saved = InMemoryPreferences()
    private val clock = FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York"))

    private fun TestScope.store() = MockBillingRepository(saved, clock, backgroundScope)

    private val yearly =
        PlusStatus.Active("plus_yearly", LocalDate.of(2027, 1, 6), trialEndsOn = LocalDate.of(2027, 1, 13))

    private fun TestScope.buy(store: MockBillingRepository, choice: CheckoutChoice): PurchaseResult {
        val result = async { store.buy("plus_yearly", "trial_7d") }
        runCurrent()
        store.answer(choice)
        runCurrent()
        assertNull("the dialog is closed", store.pending.value)
        return result.getCompleted()
    }

    @Test
    fun `plus stays after a restart and is gone right after cancel`() = runTest {
        assertEquals(PurchaseResult.Success, buy(store(), CheckoutChoice.BUY))

        val restarted = store()
        assertEquals(yearly, restarted.plusStatus.first())
        assertTrue(restarted.restore())

        restarted.cancel()
        assertEquals(PlusStatus.Free, restarted.plusStatus.first())
        assertFalse(restarted.restore())
    }

    @Test
    fun `restore without a purchase finds nothing`() = runTest {
        assertFalse(store().restore())
    }

    @Test
    fun `closing the dialog is not an error and buys nothing`() = runTest {
        val store = store()
        assertEquals(PurchaseResult.Cancelled, buy(store, CheckoutChoice.CANCEL))
        assertEquals(PlusStatus.Free, store.plusStatus.first())
    }

    @Test
    fun `a simulated error buys nothing`() = runTest {
        val store = store()
        assertTrue(buy(store, CheckoutChoice.ERROR) is PurchaseResult.Failed)
        assertEquals(PlusStatus.Free, store.plusStatus.first())
    }

    @Test
    fun `the purchase is stored after the screen that began it is gone`() = runTest {
        val store = store()
        val screen = launch { store.buy("plus_yearly", "trial_7d") }
        runCurrent()
        screen.cancelAndJoin()

        store.answer(CheckoutChoice.BUY)
        runCurrent()

        assertEquals(yearly, store.plusStatus.first())
    }

    @Test
    fun `two quick taps open one dialog and get the same result`() = runTest {
        val store = store()
        val first = async { store.buy("plus_yearly", "trial_7d") }
        val second = async { store.buy("plus_monthly", "") }
        runCurrent()
        assertEquals("plus_yearly", store.pending.value?.id)

        store.answer(CheckoutChoice.BUY)
        assertEquals(PurchaseResult.Success, first.await())
        assertEquals(PurchaseResult.Success, second.await())
        assertEquals(yearly, store.plusStatus.first())
    }

    @Test
    fun `the products are those that are on sale, in their order`() = runTest {
        val store = store()
        assertEquals(ProductsResult.Unavailable, store.products())

        store.connect(listOf(ProductOffer("plus_weekly"), ProductOffer("plus_yearly", "trial_7d")))

        val products = (store.products() as ProductsResult.Loaded).products
        assertEquals(listOf("plus_weekly", "plus_yearly"), products.map { it.id })
        assertEquals(listOf(0, 7), products.map { it.trialDays })
        assertEquals(listOf(2_990_000L, 29_990_000L), products.map { it.priceMicros })
    }
}
