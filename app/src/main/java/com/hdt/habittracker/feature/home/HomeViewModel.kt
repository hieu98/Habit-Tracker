package com.hdt.habittracker.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.core.time.TodayTicker
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.CheckInFrom
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.CheckInUseCase
import com.hdt.habittracker.domain.HabitLimit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.Home
import com.hdt.habittracker.domain.HomeBanner
import com.hdt.habittracker.domain.HomeNotice
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.ObserveHomeUseCase
import com.hdt.habittracker.domain.UserProperty
import com.hdt.habittracker.domain.banner
import com.hdt.habittracker.domain.markIfNew
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface HomeUiState {
    data object Loading : HomeUiState

    /** [celebration] is the day as it was when its last habit was done, while the sheet is open. */
    data class Content(
        val home: Home,
        val banner: HomeBanner? = null,
        val celebration: Home? = null,
    ) : HomeUiState
}

class HomeViewModel(
    observeHome: ObserveHomeUseCase,
    todayTicker: TodayTicker,
    private val checkIns: CheckInRepository,
    private val habits: HabitRepository,
    private val notices: HomeNoticeRepository,
    private val checkIn: CheckInUseCase,
    private val analytics: Analytics,
    /** Home can be behind the ad of the splash. A banner that nobody sees must not count as shown. */
    isAdOpen: Flow<Boolean> = flowOf(false),
    private val limit: HabitLimit = HabitLimit { true },
): ViewModel() {

    private val homeToday = observeHome(todayTicker.today)
    private val closedFreezeDays = MutableStateFlow(emptySet<LocalDate>())
    private val celebration = MutableStateFlow<Home?>(null)

    /** A date with the freeze days that were already shown when Home first opened on it. */
    private var shownBefore: Pair<LocalDate, Set<LocalDate>>? = null

    private var lastHabitCount: Int? = null

    val uiState: StateFlow<HomeUiState> = combine(
        homeToday.map { home -> home to freezeDaysShownBefore(home.date) },
        notices.observeShownDays(HomeNotice.STREAK_LOST),
        closedFreezeDays,
        celebration,
        isAdOpen,
    ) { (home, shownFreezeDays), closedLostStreaks, closedFreezeDays, celebration, isAdOpen ->
        HomeUiState.Content(
            home = home,
            // The empty Home has no banner, so it must not use one up.
            banner = if (home.groups.isEmpty() || isAdOpen) {
                null
            } else {
                home.banner(shownFreezeDays + closedFreezeDays, closedLostStreaks)
            },
            celebration = celebration,
        )
    }
        .onEach { content ->
            setHabitCount(content.home.totalCount)
            content.banner?.let { markAndLog(it) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    fun onCheckedChange(habitId: Long, checked: Boolean) {
        // Undo the day on screen, even if midnight passes between drawing it and the tap.
        val date = (uiState.value as? HomeUiState.Content)?.home?.date ?: return
        viewModelScope.launch {
            if (checked) {
                checkIn(habitId, CheckInFrom.HOME)
                celebrateIfAllDone()
            } else {
                checkIns.undoCheckIn(habitId, date)
            }
        }
    }

    fun onBannerClose() {
        when (val banner = (uiState.value as? HomeUiState.Content)?.banner) {
            // It is already marked as shown.
            is HomeBanner.FreezeUsed -> closedFreezeDays.update { it + banner.days }
            is HomeBanner.StreakLost -> viewModelScope.launch {
                notices.markShown(HomeNotice.STREAK_LOST, setOf(banner.lastDay))
            }
            null -> Unit
        }
    }

    fun onCelebrationClose() {
        celebration.value = null
    }

    fun onUndoArchive(habitId: Long) {
        viewModelScope.launch { if (limit.makeRoom()) habits.restore(habitId) }
    }

    private fun setHabitCount(count: Int) {
        if (count == lastHabitCount) return
        lastHabitCount = count
        analytics.set(UserProperty.HabitCount(count))
    }

    /** The banner comes again with every change of Home, its event does not. */
    private suspend fun markAndLog(banner: HomeBanner) {
        when (banner) {
            is HomeBanner.FreezeUsed ->
                if (notices.markIfNew(HomeNotice.FREEZE_USED, banner.days.toSet())) {
                    analytics.log(AnalyticsEvent.FreezeUsed(banner.days.size, banner.savedStreak))
                }
            is HomeBanner.StreakLost ->
                if (notices.markIfNew(HomeNotice.STREAK_LOST_LOGGED, setOf(banner.lastDay))) {
                    analytics.log(AnalyticsEvent.StreakLost(banner.best))
                }
        }
    }

    /** Reads Home again: after quick taps [uiState] may not have the other check-ins yet. */
    private suspend fun celebrateIfAllDone() {
        val home = homeToday.first()
        if (home.doneCount < home.totalCount) return
        if (home.date in notices.observeShownDays(HomeNotice.ALL_DONE).first()) return
        notices.markShown(HomeNotice.ALL_DONE, setOf(home.date))
        celebration.value = home
    }

    /**
     * Read once a day, so that marking the banner as shown does not take it off the screen, nor
     * does coming back from another screen.
     */
    private suspend fun freezeDaysShownBefore(date: LocalDate): Set<LocalDate> {
        shownBefore?.let { (shownDate, days) -> if (shownDate == date) return days }
        return notices.observeShownDays(HomeNotice.FREEZE_USED).first()
            .also { shownBefore = date to it }
    }
}
