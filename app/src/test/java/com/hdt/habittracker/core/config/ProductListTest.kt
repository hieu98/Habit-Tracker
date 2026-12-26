package com.hdt.habittracker.core.config

import android.app.Application
import com.hdt.habittracker.domain.ProductOffer
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** `product_id_list`, SPEC-MONETIZATION section 5.1. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ProductListTest {

    private val defaults = listOf(ProductOffer("plus_yearly", "trial_7d"), ProductOffer("plus_monthly", ""))

    private fun products(value: String) = AppConfig.from(mapOf("product_id_list" to value)).products

    private fun row(id: String, offer: String = "", type: String = "subscription") =
        """{"product_id": "$id", "offer_id": "$offer", "type": "$type"}"""

    @Test
    fun `without a value the default list is on sale`() {
        assertEquals(defaults, AppConfig().products)
        assertEquals(defaults, AppConfig.from(emptyMap()).products)
    }

    @Test
    fun `the order of the list is kept`() {
        assertEquals(
            listOf(ProductOffer("plus_weekly"), ProductOffer("plus_monthly", "trial_7d")),
            products("[${row("plus_weekly")}, ${row("plus_monthly", "trial_7d")}]"),
        )
    }

    @Test
    fun `broken JSON and an empty list give the default`() {
        for (value in listOf("", "[", "yearly,monthly", "{}", "[]", "[1, null]")) {
            assertEquals(value, defaults, products(value))
        }
    }

    @Test
    fun `an unknown id, a repeat and a wrong type drop only their row`() {
        val value = listOf(
            row("plus_lifetime"),
            row("plus_yearly", type = "inapp"),
            row("plus_monthly"),
            row("plus_monthly", "trial_7d"),
            """{"product_id": "plus_weekly"}""",
        ).joinToString(prefix = "[", postfix = "]")

        assertEquals(listOf(ProductOffer("plus_monthly")), products(value))
    }

    @Test
    fun `a list with only wrong rows gives the default`() {
        assertEquals(defaults, products("[${row("plus_lifetime")}, ${row("plus_weekly", type = "inapp")}]"))
    }

    @Test
    fun `an unknown offer means no trial`() {
        assertEquals(
            listOf(ProductOffer("plus_yearly"), ProductOffer("plus_weekly")),
            products("[${row("plus_yearly", "trial_30d")}, ${row("plus_weekly", "trial_7d")}]"),
        )
    }
}
