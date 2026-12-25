package com.hdt.habittracker.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.domain.Settings
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.domain.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Also used by MainActivity, for the theme of the whole app. */
class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {

    /** Null while loading. */
    val settings: StateFlow<Settings?> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onRemindersOnChange(on: Boolean) {
        viewModelScope.launch { repository.setRemindersOn(on) }
    }

    fun onThemeChange(theme: ThemeMode) {
        viewModelScope.launch { repository.setTheme(theme) }
    }
}
