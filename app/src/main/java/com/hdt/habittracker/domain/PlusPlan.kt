package com.hdt.habittracker.domain

/** The products of the store. [offerIds] are the free trials that a product can have. */
enum class PlusPlan(val productId: String, val offerIds: Set<String>) {
    YEARLY("plus_yearly", setOf(TRIAL_7_DAYS)),
    MONTHLY("plus_monthly", setOf(TRIAL_7_DAYS)),
    WEEKLY("plus_weekly", emptySet()),
}

const val TRIAL_7_DAYS = "trial_7d"
