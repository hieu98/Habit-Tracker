package com.hdt.habittracker.feature.habitdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.core.time.TodayTicker
import com.hdt.habittracker.domain.HabitDetail
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.ObserveHabitDetailUseCase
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
) : ViewModel() {

    val uiState: StateFlow<HabitDetailUiState> = observeHabitDetail(habitId, todayTicker.today)
        .map { HabitDetailUiState.Content(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitDetailUiState.Loading)

    private val removedChannel = Channel<HabitRemoval>(Channel.BUFFERED)

    /** Sent once the change is stored: closing the screen cancels what this ViewModel still does. */
    val removed: Flow<HabitRemoval> = removedChannel.receiveAsFlow()

    fun onArchive() {
        viewModelScope.launch {
            habits.archive(habitId)
            removedChannel.send(HabitRemoval.ARCHIVED)
        }
    }

    fun onDelete() {
        viewModelScope.launch {
            habits.delete(habitId)
            removedChannel.send(HabitRemoval.DELETED)
        }
    }
}
