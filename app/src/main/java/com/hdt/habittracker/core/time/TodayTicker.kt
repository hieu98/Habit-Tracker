package com.hdt.habittracker.core.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest

/** The user's current local date, kept up to date while [today] is collected. */
class TodayTicker(private val context: Context, private val clock: Clock) {

    @OptIn(ExperimentalCoroutinesApi::class)
    val today: Flow<LocalDate> = clockChanges()
        .transformLatest {
            while (true) {
                val zone = clock.zone
                val date = clock.instant().atZone(zone).toLocalDate()
                emit(date)
                val nextMidnight = date.plusDays(1).atStartOfDay(zone).toInstant()
                // Rounded up, so that it never wakes just before midnight.
                delay(Duration.between(clock.instant(), nextMidnight).plusNanos(999_999).toMillis())
            }
        }
        .distinctUntilChanged()

    /** Emits once the receiver is registered, then on every change to the device clock. */
    private fun clockChanges(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            // delay() stands still while the device sleeps, so it can miss midnight.
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        context.registerReceiver(receiver, filter)
        trySend(Unit)
        awaitClose { context.unregisterReceiver(receiver) }
    }.conflate()
}
