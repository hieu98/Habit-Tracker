package com.hdt.habittracker.feature.habitdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.core.time.TodayTicker
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.HabitDetail
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.ObserveHabitDetailUseCase
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface HabitDetailUiState {
    data object Loading : HabitDetailUiState
    data class Content(val detail: HabitDetail) : HabitDetailUiState
}

/** What happened to the habit. Either way it is gone from Home, so the screen has to close. */
enum class HabitRemoval { ARCHIVED, DELETED }

class HabitDetailViewModel(
    private val habitId: Long,
    observeHabitDetail: ObserveHabitDetailUseCase,
    todayTicker: TodayTicker,
    private val habits: HabitRepository,
    private val analytics: Analytics,
) : ViewModel() {

    val uiState: StateFlow<HabitDetailUiState> = observeHabitDetail(habitId, todayTicker.today)
        .map { HabitDetailUiState.Content(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitDetailUiState.Loading)

    private val removedChannel = Channel<HabitRemoval>(Channel.BUFFERED)

    /** Sent once the change is stored: closing the screen cancels what this ViewModel still does. */
    val removed: Flow<HabitRemoval> = removedChannel.receiveAsFlow()

    private var isRemoving = false

    fun onArchive() = remove(HabitRemoval.ARCHIVED)

    fun onDelete() = remove(HabitRemoval.DELETED)

    private fun remove(removal: HabitRemoval) {
        val detail = (uiState.value as? HabitDetailUiState.Content)?.detail ?: return
        // A second tap before the screen closes would log the event twice.
        if (isRemoving) return
        isRemoving = true
        // After a flight west the habit can be from tomorrow.
        val ageDays = ChronoUnit.DAYS.between(detail.habit.createdDate, detail.today).coerceAtLeast(0)
        viewModelScope.launch {
            when (removal) {
                HabitRemoval.ARCHIVED -> {
                    habits.archive(habitId)
                    analytics.log(AnalyticsEvent.HabitArchived(ageDays))
                }
                HabitRemoval.DELETED -> {
                    habits.delete(habitId)
                    analytics.log(AnalyticsEvent.HabitDeleted(ageDays))
                }
            }
            removedChannel.send(removal)
        }
    }
}
