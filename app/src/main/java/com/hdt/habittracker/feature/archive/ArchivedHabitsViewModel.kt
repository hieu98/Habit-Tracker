package com.hdt.habittracker.feature.archive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitLimit
import com.hdt.habittracker.domain.HabitRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ArchivedHabitsUiState {
    data object Loading : ArchivedHabitsUiState
    data class Content(val habits: List<Habit>) : ArchivedHabitsUiState
}

class ArchivedHabitsViewModel(
    private val habits: HabitRepository,
    private val limit: HabitLimit = HabitLimit { true },
) : ViewModel() {

    val uiState: StateFlow<ArchivedHabitsUiState> = habits.observeHabits()
        .map { habits -> ArchivedHabitsUiState.Content(habits.filter { it.archivedAt != null }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArchivedHabitsUiState.Loading)

    fun onRestore(habitId: Long) {
        viewModelScope.launch { if (limit.makeRoom()) habits.restore(habitId) }
    }
}
