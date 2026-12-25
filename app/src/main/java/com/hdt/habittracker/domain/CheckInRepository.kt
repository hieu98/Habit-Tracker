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

    /** The days on which the user was given a freeze. */
    fun observeFreezeDates(): Flow<List<LocalDate>>

    /** Gives a freeze for the user's current day. Does nothing if that day already has one. */
    suspend fun addFreezeGrant(source: FreezeSource)
}
