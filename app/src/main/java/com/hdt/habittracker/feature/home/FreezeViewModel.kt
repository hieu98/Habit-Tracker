package com.hdt.habittracker.feature.home

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.time.TodayTicker
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FreezeSource
import com.hdt.habittracker.domain.ObserveHomeUseCase
import com.hdt.habittracker.domain.PlusStatus
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long the button says that a video is loading. */
private val VIDEO_WAIT = 10.seconds

/** The waiting screen before the video, so that no tap lands on the ad. */
private val BEFORE_VIDEO = 1.seconds

/** After that the waiting screen gives up. With [BEFORE_VIDEO] it is never up longer than 3 seconds. */
private val OPEN_VIDEO = 2.seconds

private const val MAX_FREEZES = 2

/** The button in the freeze sheet. */
enum class FreezeButton { WATCH, ADD, FULL, TAKEN_TODAY, LOADING, NO_VIDEO }

/** [button] is null when there is none. [isAdded] is true until the new freeze has been shown. */
data class FreezeUiState(
    val button: FreezeButton? = null,
    val isWaiting: Boolean = false,
    val isAdded: Boolean = false,
)

private enum class Video { LOADING, READY, NONE }

class FreezeViewModel(
    observeHome: ObserveHomeUseCase,
    todayTicker: TodayTicker,
    private val checkIns: CheckInRepository,
    billing: BillingRepository,
    private val ads: AdManager,
    private val config: ConfigRepository,
    private val analytics: Analytics,
) : ViewModel() {

    private val video = MutableStateFlow(Video.LOADING)
    private val offersVideo = MutableStateFlow(false)
    private val isWaiting = MutableStateFlow(false)
    private val isAdded = MutableStateFlow(false)
    private var loading: Job? = null
    private var watching: Job? = null

    private val button = combine(
        observeHome(todayTicker.today),
        checkIns.observeFreezeDates(),
        billing.plusStatus.map { it is PlusStatus.Active },
        video,
        offersVideo,
    ) { home, freezeDates, isPlus, video, offersVideo ->
        when {
            !isPlus && !offersVideo -> null
            home.freezes >= MAX_FREEZES -> FreezeButton.FULL
            home.date in freezeDates -> FreezeButton.TAKEN_TODAY
            isPlus -> FreezeButton.ADD
            video == Video.READY -> FreezeButton.WATCH
            video == Video.LOADING -> FreezeButton.LOADING
            else -> FreezeButton.NO_VIDEO
        }
    }

    val uiState: StateFlow<FreezeUiState> =
        combine(button, isWaiting, isAdded, ads.isAdOpen) { button, isWaiting, isAdded, isAdOpen ->
            FreezeUiState(button, isWaiting, isAdded && !isAdOpen)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FreezeUiState())

    fun onSheetOpen() = load()

    fun onAdd() {
        viewModelScope.launch { grant(FreezeSource.PLUS) }
    }

    fun onRetry() = load()

    /** [isResumed] is about the activity. It stays true when the SDK shows nothing. */
    fun onWatch(activity: Activity, isResumed: StateFlow<Boolean>) {
        if (watching?.isActive == true || isWaiting.value) return
        isWaiting.value = true
        watching = viewModelScope.launch {
            delay(BEFORE_VIDEO)
            // The user has left the app in the meantime.
            if (!isResumed.value) {
                isWaiting.value = false
                return@launch
            }
            val giveUp = launch {
                delay(OPEN_VIDEO)
                video.value = Video.NONE
                isWaiting.value = false
            }
            val opened = launch {
                ads.isAdOpen.first { it }
                giveUp.cancel()
                isWaiting.value = false
            }
            val wasShown = ads.showReward(activity, isResumed, config.current()) { grant(FreezeSource.VIDEO) }
            giveUp.cancel()
            opened.cancel()
            isWaiting.value = false
            if (wasShown) load() else video.value = Video.NONE
        }
    }

    fun onAddedShown() {
        isAdded.value = false
    }

    private fun load() {
        if (loading?.isActive == true) return
        video.value = Video.LOADING
        loading = viewModelScope.launch {
            val current = config.current()
            offersVideo.value = ads.offersReward(current)
            if (!offersVideo.value) return@launch
            val isReady = withTimeoutOrNull(VIDEO_WAIT) { ads.awaitReward(current) } != null
            video.value = if (isReady) Video.READY else Video.NONE
        }
    }

    private suspend fun grant(source: FreezeSource) {
        checkIns.addFreezeGrant(source)
        analytics.log(AnalyticsEvent.FreezeAdded(source))
        isAdded.value = true
    }
}
