package com.hdt.habittracker.domain

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Every check-in goes through here, so that each one is logged. Has to be a single instance. */
class CheckInUseCase(
    private val checkIns: CheckInRepository,
    private val observeHome: ObserveHomeUseCase,
    private val notices: HomeNoticeRepository,
    private val analytics: Analytics,
) {
    /** Two quick taps would otherwise both take the new check-in for their own. */
    private val mutex = Mutex()

    suspend operator fun invoke(habitId: Long, from: CheckInFrom) = mutex.withLock {
        val before = checkIns.observeCheckIns().first().toSet()
        checkIns.checkIn(habitId)
        val after = checkIns.observeCheckIns().first()
        val added = after.find { it.habitId == habitId && it !in before } ?: return@withLock

        val home = observeHome(flowOf(added.localDate)).first()
        val isFirstToday = after.count { it.localDate == added.localDate } == 1
        analytics.log(AnalyticsEvent.CheckedIn(from, home.streak, isFirstToday))
        if (home.totalCount > 0 && home.doneCount == home.totalCount &&
            notices.markIfNew(HomeNotice.ALL_DONE_LOGGED, setOf(home.date))
        ) {
            analytics.log(AnalyticsEvent.AllDone(home.totalCount, home.streak))
        }
    }
}
