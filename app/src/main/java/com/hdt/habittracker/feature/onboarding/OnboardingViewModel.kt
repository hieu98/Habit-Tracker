package com.hdt.habittracker.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.Goal
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.HabitTemplate
import com.hdt.habittracker.domain.ObserveHomeUseCase
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.templates
import java.io.Serializable
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val STATE_KEY = "onboarding"

/** [Serializable] so that it fits in a [SavedStateHandle]. */
sealed interface OnboardingUiState : Serializable {

    /** Steps 1 and 2. Nothing is stored yet. */
    data class Choosing(
        val goal: Goal = Goal.HEALTH,
        val selected: Set<HabitTemplate> = setOf(goal.templates.first()),
        val isPickingHabits: Boolean = false,
    ) : OnboardingUiState

    data class FirstCheckIn(val habitId: Long, val template: HabitTemplate) : OnboardingUiState

    data class StreakStarted(val date: LocalDate, val streak: Int) : OnboardingUiState
}

class OnboardingViewModel(
    private val habits: HabitRepository,
    private val checkIns: CheckInRepository,
    private val onboarding: OnboardingRepository,
    private val observeHome: ObserveHomeUseCase,
    private val clock: Clock,
    // The default is only for Koin's verify(), as in HabitFormViewModel.
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    val uiState: StateFlow<OnboardingUiState> =
        savedState.getStateFlow(STATE_KEY, OnboardingUiState.Choosing())

    private var isSaving = false

    fun onGoalSelect(goal: Goal) = choose {
        // Tapping the same goal again keeps the habits picked for it.
        if (it.goal == goal) it else OnboardingUiState.Choosing(goal)
    }

    fun onContinue() = choose { it.copy(isPickingHabits = true) }

    fun onBackToGoal() = choose { it.copy(isPickingHabits = false) }

    fun onHabitToggle(template: HabitTemplate) = choose {
        val selected = if (template in it.selected) it.selected - template else it.selected + template
        it.copy(selected = selected)
    }

    fun onSkip() {
        viewModelScope.launch { onboarding.setDone() }
    }

    /** [nameOf] gives the text to store as the name of the habit. */
    fun onStart(nameOf: (HabitTemplate) -> String) {
        val choice = uiState.value as? OnboardingUiState.Choosing ?: return
        val templates = choice.goal.templates.filter { it in choice.selected }
        // A second tap before the next step opens would store the habits twice.
        if (templates.isEmpty() || isSaving) return
        isSaving = true
        viewModelScope.launch {
            // Leaving the app halfway would store the habits again after the next start.
            val firstId = withContext(NonCancellable) {
                val ids = templates.mapIndexed { index, template ->
                    habits.add(template.toHabit(name = nameOf(template), sortOrder = index))
                }
                onboarding.setDone()
                ids.first()
            }
            savedState[STATE_KEY] = OnboardingUiState.FirstCheckIn(firstId, templates.first())
        }
    }

    fun onCheckIn() {
        val step = uiState.value as? OnboardingUiState.FirstCheckIn ?: return
        viewModelScope.launch {
            checkIns.checkIn(step.habitId)
            val home = observeHome(flowOf(LocalDate.now(clock))).first()
            savedState[STATE_KEY] = OnboardingUiState.StreakStarted(home.date, home.streak)
        }
    }

    private fun choose(change: (OnboardingUiState.Choosing) -> OnboardingUiState.Choosing) {
        val choice = uiState.value as? OnboardingUiState.Choosing ?: return
        // What is being stored must not change any more.
        if (!isSaving) savedState[STATE_KEY] = change(choice)
    }

    private fun HabitTemplate.toHabit(name: String, sortOrder: Int) = Habit(
        name = name,
        emoji = emoji,
        colorIndex = colorIndex,
        timeOfDay = timeOfDay,
        sortOrder = sortOrder,
        createdDate = LocalDate.now(clock),
    )
}
