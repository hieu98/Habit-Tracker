package com.hdt.habittracker.core.config

import com.hdt.habittracker.domain.PlusPlan
import com.hdt.habittracker.domain.ProductOffer
import com.hdt.habittracker.domain.TRIAL_7_DAYS
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal val DefaultProducts = listOf(
    ProductOffer(PlusPlan.YEARLY.productId, TRIAL_7_DAYS),
    ProductOffer(PlusPlan.MONTHLY.productId),
)

/** `product_id_list`, SPEC-MONETIZATION section 5.1. A wrong row is dropped on its own. */
internal fun String.toProducts(): List<ProductOffer> {
    val json = try {
        JSONArray(this)
    } catch (_: JSONException) {
        return DefaultProducts
    }
    return List(json.length()) { json.opt(it) as? JSONObject }
        .mapNotNull { row ->
            if (row == null || row.opt("type") != "subscription") return@mapNotNull null
            val plan = PlusPlan.entries.find { it.productId == row.opt("product_id") } ?: return@mapNotNull null
            val offerId = (row.opt("offer_id") as? String)?.takeIf { it in plan.offerIds }
            ProductOffer(plan.productId, offerId.orEmpty())
        }
        .distinctBy { it.productId }
        .ifEmpty { DefaultProducts }
}
