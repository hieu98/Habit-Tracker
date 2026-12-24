package com.hdt.habittracker.domain

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface CheckInRepository {

    /** Every check-in, including those of archived and deleted habits. */
    fun observeCheckIns(): Flow<List<CheckIn>>

    /** Checks in for the user's current day. Does nothing if that day is already checked in. */
    suspend fun checkIn(habitId: Long)

    /** Removes the check-in of [localDate] for good. */
    suspend fun undoCheckIn(habitId: Long, localDate: LocalDate)
}
