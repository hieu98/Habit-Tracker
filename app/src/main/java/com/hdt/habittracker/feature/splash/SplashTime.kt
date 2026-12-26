package com.hdt.habittracker.feature.splash

import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** The clock of the splash. It stands still while the user is asked for something. */
class SplashTime(private val source: TimeSource) : TimeMark {
    private val start = source.markNow()
    private var pausedBefore = Duration.ZERO
    private var pausedAt: TimeMark? = null

    val isPaused: Boolean get() = pausedAt != null

    @Synchronized
    fun setPaused(paused: Boolean) {
        val since = pausedAt
        if (paused && since == null) pausedAt = source.markNow()
        if (!paused && since != null) {
            pausedBefore += since.elapsedNow()
            pausedAt = null
        }
    }

    @Synchronized
    override fun elapsedNow(): Duration =
        start.elapsedNow() - pausedBefore - (pausedAt?.elapsedNow() ?: Duration.ZERO)
}
