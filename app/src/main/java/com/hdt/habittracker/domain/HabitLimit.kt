package com.hdt.habittracker.domain

/** The limit of active habits for free users. */
fun interface HabitLimit {
    /**
     * True when one more habit may be added or restored. At the limit it opens the paywall and
     * waits until that is closed, so the caller only has to go on when the user bought Plus.
     */
    suspend fun makeRoom(): Boolean
}
