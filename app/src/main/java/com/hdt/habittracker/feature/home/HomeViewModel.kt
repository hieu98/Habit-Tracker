package com.hdt.habittracker.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.core.time.TodayTicker
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.Home
import com.hdt.habittracker.domain.ObserveHomeUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Content(val home: Home) : HomeUiState
}

class HomeViewModel(
    observeHome: ObserveHomeUseCase,
    todayTicker: TodayTicker,
    private val checkIns: CheckInRepository,
    private val habits: HabitRepository,
): ViewModel() {

    val uiState: StateFlow<HomeUiState> = observeHome(todayTicker.today)
        .map { HomeUiState.Content(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    fun onCheckedChange(habitId: Long, checked: Boolean) {
        // Undo the day on screen, even if midnight passes between drawing it and the tap.
        val date = (uiState.value as? HomeUiState.Content)?.home?.date ?: return
        viewModelScope.launch {
            if (checked) checkIns.checkIn(habitId) else checkIns.undoCheckIn(habitId, date)
        }
    }

    fun onUndoArchive(habitId: Long) {
        viewModelScope.launch { habits.restore(habitId) }
    }
}
