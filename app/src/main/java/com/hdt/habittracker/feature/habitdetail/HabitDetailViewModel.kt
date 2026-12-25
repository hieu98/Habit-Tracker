package com.hdt.habittracker.feature.habitdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.core.time.TodayTicker
import com.hdt.habittracker.domain.HabitDetail
import com.hdt.habittracker.domain.ObserveHabitDetailUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface HabitDetailUiState {
    data object Loading : HabitDetailUiState
    data class Content(val detail: HabitDetail) : HabitDetailUiState
}

class HabitDetailViewModel(
    habitId: Long,
    observeHabitDetail: ObserveHabitDetailUseCase,
    todayTicker: TodayTicker,
) : ViewModel() {

    val uiState: StateFlow<HabitDetailUiState> = observeHabitDetail(habitId, todayTicker.today)
        .map { HabitDetailUiState.Content(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitDetailUiState.Loading)
}
