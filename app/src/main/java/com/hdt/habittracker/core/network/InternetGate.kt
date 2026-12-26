package com.hdt.habittracker.core.network

import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.PlusStatus
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/** So that a change from wifi to mobile data does not flash the dialog. */
private val OFFLINE_GRACE = 2.seconds

/**
 * Whether the app is blocked for the lack of a network, SPEC-MONETIZATION section 1.3. [scope] has
 * to live as long as the process.
 */
class InternetGate(
    private val network: NetworkStatus,
    private val config: ConfigRepository,
    /** Null for a user who is never Plus, in tests. */
    private val billing: BillingRepository?,
    private val scope: CoroutineScope,
) {
    private val blocked = MutableStateFlow<Boolean?>(null)

    /** Null until the first check, which does not wait. */
    val isBlocked: StateFlow<Boolean?> = blocked.asStateFlow()

    private val rechecks = MutableStateFlow(0)
    private val isStarted = AtomicBoolean()

    /** Of the newest start of the app. */
    private val noMonetization = MutableStateFlow<Boolean?>(null)

    /** Every start of the app calls it. The network is watched only once per process. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(noMonetization: Boolean?) {
        this.noMonetization.value = noMonetization
        if (!isStarted.compareAndSet(false, true)) return
        val online = merge(network.online(), rechecks.drop(1).map { network.isOnline() })
        var isFirst = true
        scope.launch {
            val isPlus = billing?.plusStatus?.map { it is PlusStatus.Active } ?: flowOf(false)
            val configs = this@InternetGate.noMonetization.flatMapLatest { config.changes(it) }
            combine(online, configs, isPlus) { isOnline, config, plus ->
                // no_monetization turns adsEnabled off.
                !isOnline && config.requireInternet && config.adsEnabled && !plus
            }
                .distinctUntilChanged()
                .transformLatest {
                    val wait = it && !isFirst
                    isFirst = false
                    if (wait) delay(OFFLINE_GRACE)
                    emit(it)
                }
                .collect { blocked.value = it }
        }
    }

    /** `Try again`. */
    fun recheck() {
        rechecks.value++
    }

    /** Returns when the app can be used. Call [start] before it. */
    suspend fun awaitOpen() {
        blocked.first { it == false }
    }
}
