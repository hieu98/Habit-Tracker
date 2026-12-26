package com.hdt.habittracker.core.paywall

import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.HabitLimit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.PaywallTrigger
import com.hdt.habittracker.domain.PlusStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** One opening of the paywall. */
class PaywallRequest(val trigger: PaywallTrigger) {
    internal val bought = CompletableDeferred<Boolean>()
}

/**
 * Whether the paywall is open. It lies above the screen that opened it, so closing it leaves the
 * user where they were.
 */
class Paywall(
    private val config: ConfigRepository,
    private val billing: BillingRepository,
    private val habits: HabitRepository,
    private val analytics: Analytics,
) : HabitLimit {

    private val request = MutableStateFlow<PaywallRequest?>(null)
    val current: StateFlow<PaywallRequest?> = request.asStateFlow()

    /** False when there is nothing to sell: `paywall_enabled` is off, or the user has Plus. */
    val isOnSale: Flow<Boolean> = combine(billing.plusStatus, config.updates()) { status, current ->
        status !is PlusStatus.Active && current.paywallEnabled
    }

    /** Does nothing while the paywall is already open. */
    fun show(trigger: PaywallTrigger): PaywallRequest? {
        val new = PaywallRequest(trigger)
        return new.takeIf { request.compareAndSet(null, it) }
    }

    /** Once, between the onboarding and Home. */
    suspend fun showAfterOnboarding() {
        if (config.current().paywallAfterOnboarding && isOnSale.first()) show(PaywallTrigger.ONBOARDING)
    }

    fun close(closing: PaywallRequest, bought: Boolean) {
        request.compareAndSet(closing, null)
        closing.bought.complete(bought)
    }

    /** For a new start of the app: this object may outlive the activity that opened the paywall. */
    fun dropLeftover() {
        request.value?.let { close(it, bought = false) }
    }

    override suspend fun makeRoom(): Boolean {
        val limit = config.current().freeHabitLimit
        // The count first: with room left nothing has to be asked about Plus.
        if (habits.observeHabits().first().count { it.archivedAt == null } < limit) return true
        if (!isOnSale.first()) return true
        analytics.log(AnalyticsEvent.HabitLimitHit(limit))
        val opened = show(PaywallTrigger.HABIT_LIMIT) ?: return false
        return try {
            opened.bought.await()
        } finally {
            // Nobody waits any more, for example because the screen was left.
            request.compareAndSet(opened, null)
        }
    }
}
