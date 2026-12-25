package com.hdt.habittracker.domain

import kotlinx.coroutines.flow.Flow

interface OnboardingRepository {

    /** True once the user skipped the onboarding or stored the habits picked in it. */
    val isDone: Flow<Boolean>

    suspend fun setDone()
}
