package com.hdt.habittracker.domain

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** What Home tells the user at most once for a day. */
enum class HomeNotice {
    /** The day is the missed day that a freeze saved. */
    FREEZE_USED,

    /** The day is the last one before the streak was lost, and the user closed the banner. */
    STREAK_LOST,

    /** The day is the one on which every habit was done. */
    ALL_DONE,
}

interface HomeNoticeRepository {

    fun observeShownDays(notice: HomeNotice): Flow<Set<LocalDate>>

    suspend fun markShown(notice: HomeNotice, days: Set<LocalDate>)
}
