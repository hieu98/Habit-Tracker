package com.hdt.habittracker.feature.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.domain.OnboardingRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [noMonetization] comes from the intent, see [ConfigRepository.load]. */
class SplashViewModel(
    noMonetization: Boolean?,
    onboarding: OnboardingRepository,
    config: ConfigRepository,
) : ViewModel() {

    /** Null while loading. */
    val isOnboardingDone: StateFlow<Boolean?> = onboarding.isDone
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val configLoad = viewModelScope.launch { config.load(noMonetization) }

    suspend fun awaitConfig() = configLoad.join()
}
