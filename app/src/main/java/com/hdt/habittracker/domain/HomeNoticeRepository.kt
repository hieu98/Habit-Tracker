package com.hdt.habittracker.domain

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** What Home tells the user at most once for a day. */
enum class HomeNotice {
    /** The day is the missed day that a freeze saved. */
    FREEZE_USED,

    /** The day is the last one before the streak was lost, and the user closed the banner. */
    STREAK_LOST,

    /** The day is the one on which every habit was done. */
    ALL_DONE,

    /** Like [ALL_DONE], but for the event: a day can also be finished with Home closed. */
    ALL_DONE_LOGGED,

    /** The day is the last one before the lost streak whose event was logged. */
    STREAK_LOST_LOGGED,
}

interface HomeNoticeRepository {

    fun observeShownDays(notice: HomeNotice): Flow<Set<LocalDate>>

    suspend fun markShown(notice: HomeNotice, days: Set<LocalDate>)
}

/** Marks [days] and returns true, or returns false if all of them were marked before. */
suspend fun HomeNoticeRepository.markIfNew(notice: HomeNotice, days: Set<LocalDate>): Boolean {
    if (observeShownDays(notice).first().containsAll(days)) return false
    markShown(notice, days)
    return true
}
