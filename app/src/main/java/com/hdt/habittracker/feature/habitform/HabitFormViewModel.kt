package com.hdt.habittracker.feature.habitform

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitLimit
import com.hdt.habittracker.domain.HabitNameError
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.HabitSource
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.domain.TimeOfDay
import com.hdt.habittracker.domain.habitNameError
import java.io.Serializable
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Opens the form for a new habit. Same value as the id of a [Habit] that is not stored yet. */
const val NEW_HABIT_ID = 0L

private const val FORM_KEY = "form"

/** [Serializable] so that it fits in a [SavedStateHandle]. */
data class HabitForm(
    val name: String = "",
    val emoji: String = "💧",
    val colorIndex: Int = 0,
    val timeOfDay: TimeOfDay = TimeOfDay.ANYTIME,
    val reminderTime: LocalTime? = null,
) : Serializable

sealed interface HabitFormUiState {
    data object Loading : HabitFormUiState

    data class Content(
        val isNew: Boolean,
        val initialForm: HabitForm,
        val form: HabitForm = initialForm,
        val saveAttempted: Boolean = false,
        /** The switch for all habits in Settings. It cannot change while the form is open. */
        val remindersOn: Boolean = true,
    ) : HabitFormUiState {
        val hasChanges: Boolean get() = form != initialForm

        /** An empty name is only an error once the user tries to save it. */
        val nameError: HabitNameError?
            get() = habitNameError(form.name).takeIf { it != HabitNameError.EMPTY || saveAttempted }
    }
}

class HabitFormViewModel(
    private val habitId: Long,
    private val habits: HabitRepository,
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val analytics: Analytics,
    // The default tells Koin's verify() that no module has to declare it: the ViewModel factory
    // passes the real one.
    private val savedState: SavedStateHandle = SavedStateHandle(),
    /** How the form of a new habit opens. */
    newForm: HabitForm = HabitForm(),
    /** Where a new habit comes from. */
    private val source: HabitSource = HabitSource.CUSTOM,
    private val limit: HabitLimit = HabitLimit { true },
) : ViewModel() {

    private val _uiState = MutableStateFlow<HabitFormUiState>(HabitFormUiState.Loading)
    val uiState: StateFlow<HabitFormUiState> = _uiState.asStateFlow()

    private val savedChannel = Channel<Unit>(Channel.BUFFERED)
    val saved: Flow<Unit> = savedChannel.receiveAsFlow()

    private var isSaving = false

    init {
        viewModelScope.launch {
            open(if (habitId == NEW_HABIT_ID) newForm else storedHabit().toForm())
        }
    }

    fun onNameChange(name: String) = edit { it.copy(name = name) }

    fun onEmojiChange(emoji: String) = edit { it.copy(emoji = emoji) }

    fun onColorChange(colorIndex: Int) = edit { it.copy(colorIndex = colorIndex) }

    fun onTimeOfDayChange(timeOfDay: TimeOfDay) = edit { it.copy(timeOfDay = timeOfDay) }

    fun onReminderTimeChange(reminderTime: LocalTime?) = edit { it.copy(reminderTime = reminderTime) }

    fun onSave() {
        val content = _uiState.value as? HabitFormUiState.Content ?: return
        if (habitNameError(content.form.name) != null) {
            _uiState.value = content.copy(saveAttempted = true)
            return
        }
        // A second tap before the screen closes would store the habit twice.
        if (isSaving) return
        isSaving = true
        viewModelScope.launch {
            // The paywall was closed without a purchase: the form stays as it is.
            if (habitId == NEW_HABIT_ID && !limit.makeRoom()) {
                isSaving = false
                return@launch
            }
            store(content.form)
            savedChannel.send(Unit)
        }
    }

    private suspend fun open(initialForm: HabitForm) {
        _uiState.value = HabitFormUiState.Content(
            isNew = habitId == NEW_HABIT_ID,
            initialForm = initialForm,
            form = savedState[FORM_KEY] ?: initialForm,
            remindersOn = settings.settings.first().remindersOn,
        )
    }

    private fun edit(change: (HabitForm) -> HabitForm) {
        val content = _uiState.value as? HabitFormUiState.Content ?: return
        val form = change(content.form)
        savedState[FORM_KEY] = form
        _uiState.value = content.copy(form = form)
    }

    private suspend fun store(form: HabitForm) {
        if (habitId == NEW_HABIT_ID) {
            val lastSortOrder = habits.observeHabits().first().maxOfOrNull { it.sortOrder } ?: -1
            habits.add(
                Habit(
                    name = form.name.trim(),
                    emoji = form.emoji,
                    colorIndex = form.colorIndex,
                    timeOfDay = form.timeOfDay,
                    reminderTime = form.reminderTime,
                    sortOrder = lastSortOrder + 1,
                    createdDate = LocalDate.now(clock),
                ),
            )
            analytics.log(
                AnalyticsEvent.HabitCreated(
                    source = source,
                    hasReminder = form.reminderTime != null,
                    activeCount = habits.observeHabits().first().count { it.archivedAt == null },
                ),
            )
        } else {
            habits.update(
                storedHabit().copy(
                    name = form.name.trim(),
                    emoji = form.emoji,
                    colorIndex = form.colorIndex,
                    timeOfDay = form.timeOfDay,
                    reminderTime = form.reminderTime,
                ),
            )
        }
    }

    private suspend fun storedHabit(): Habit = habits.observeHabits().first().first { it.id == habitId }
}

private fun Habit.toForm() = HabitForm(
    name = name,
    emoji = emoji,
    colorIndex = colorIndex,
    timeOfDay = timeOfDay,
    reminderTime = reminderTime,
)
