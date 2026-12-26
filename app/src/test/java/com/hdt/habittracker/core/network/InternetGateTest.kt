package com.hdt.habittracker.core.network

import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.PlusStatus
import com.hdt.habittracker.domain.ProductOffer
import com.hdt.habittracker.domain.ProductsResult
import com.hdt.habittracker.domain.PurchaseResult
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InternetGateTest {

    private val isOnline = MutableStateFlow(true)
    private val network = object : NetworkStatus {
        override fun isOnline() = isOnline.value
        override fun online() = isOnline
    }

    private fun config(values: Map<String, String>) = ConfigRepository(
        remote = object : RemoteValues {
            override suspend fun fetchAndActivate() = Unit
            override suspend fun active() = values
        },
        dataStore = InMemoryPreferences(),
        isDebug = false,
    )

    private val plus = object : BillingRepository {
        override val plusStatus = flowOf<PlusStatus>(PlusStatus.Active("plus_yearly", LocalDate.EPOCH, null))
        override suspend fun connect(products: List<ProductOffer>) = Unit
        override suspend fun products() = ProductsResult.Unavailable
        override suspend fun buy(productId: String, offerId: String) = PurchaseResult.Cancelled
        override suspend fun restore() = false
        override suspend fun cancel() = Unit
    }

    private fun TestScope.gate(
        values: Map<String, String> = emptyMap(),
        billing: BillingRepository? = null,
        network: NetworkStatus = this@InternetGateTest.network,
    ) = InternetGate(network, config(values), billing, backgroundScope).also {
        it.start(null)
        runCurrent()
    }

    @Test
    fun `less than 2 seconds without a network shows nothing`() = runTest {
        val gate = gate()

        isOnline.value = false
        advanceTimeBy(1_999.milliseconds)
        isOnline.value = true
        advanceTimeBy(10_000.milliseconds)

        assertEquals(false, gate.isBlocked.value)
    }

    @Test
    fun `more than 2 seconds blocks, and the network opens again at once`() = runTest {
        val gate = gate()

        isOnline.value = false
        advanceTimeBy(2_001.milliseconds)
        assertEquals(true, gate.isBlocked.value)

        isOnline.value = true
        runCurrent()
        assertEquals(false, gate.isBlocked.value)
    }

    @Test
    fun `a start without a network blocks at once`() = runTest {
        isOnline.value = false

        assertEquals(true, gate().isBlocked.value)
    }

    @Test
    fun `try again reads the network again`() = runTest {
        var real = false
        // A network whose callback is late.
        val gate = gate(network = { real })

        gate.recheck()
        runCurrent()
        assertEquals(true, gate.isBlocked.value)

        real = true
        gate.recheck()
        runCurrent()
        assertEquals(false, gate.isBlocked.value)
    }

    private fun TestScope.assertNotBlocked(
        values: Map<String, String> = emptyMap(),
        billing: BillingRepository? = null,
    ) {
        isOnline.value = false
        assertEquals(false, gate(values, billing).isBlocked.value)
    }

    @Test
    fun `Plus is not blocked`() = runTest { assertNotBlocked(billing = plus) }

    @Test
    fun `ads_enabled off is not blocked`() = runTest { assertNotBlocked(mapOf("ads_enabled" to "false")) }

    @Test
    fun `require_internet off is not blocked`() = runTest {
        assertNotBlocked(mapOf("require_internet" to "false"))
    }

    @Test
    fun `no_monetization is not blocked`() = runTest {
        isOnline.value = false
        val repository = ConfigRepository(
            remote = object : RemoteValues {
                override suspend fun fetchAndActivate() = Unit
                override suspend fun active() = emptyMap<String, String>()
            },
            dataStore = InMemoryPreferences(),
            isDebug = true,
        )
        val gate = InternetGate(network, repository, billing = null, backgroundScope)

        gate.start(noMonetization = true)
        runCurrent()

        assertEquals(false, gate.isBlocked.value)
    }

    @Test
    fun `no_monetization of a later start in the same process opens the app`() = runTest {
        isOnline.value = false
        val repository = ConfigRepository(
            remote = object : RemoteValues {
                override suspend fun fetchAndActivate() = Unit
                override suspend fun active() = emptyMap<String, String>()
            },
            dataStore = InMemoryPreferences(),
            isDebug = true,
        )
        val gate = InternetGate(network, repository, billing = null, backgroundScope)
        gate.start(noMonetization = null)
        runCurrent()
        assertEquals(true, gate.isBlocked.value)

        gate.start(noMonetization = true)
        runCurrent()

        assertEquals(false, gate.isBlocked.value)
    }
}
