package com.hdt.habittracker.domain

import java.time.LocalDate

/** How many days before today still count as news. Within them a weekday names only one day. */
private const val RECENT_DAYS = 6

sealed interface HomeBanner {

    /** [savedStreak] is the streak at the time of the first of the missed [days]. */
    data class FreezeUsed(val days: List<LocalDate>, val savedStreak: Int) : HomeBanner

    /** [lastDay] is the last day with a check-in, which tells one lost streak from another. */
    data class StreakLost(val best: Int, val lastDay: LocalDate) : HomeBanner
}

/** The banner for this day, leaving out what the user has already seen or closed. */
fun Home.banner(
    shownFreezeDays: Set<LocalDate> = emptySet(),
    closedLostStreaks: Set<LocalDate> = emptySet(),
): HomeBanner? {
    if (streak == 0) {
        val lastDay = doneDays.maxOrNull() ?: return null
        return HomeBanner.StreakLost(bestStreak, lastDay).takeIf { lastDay !in closedLostStreaks }
    }
    val freezeDays = generateSequence(date.minusDays(1)) { it.minusDays(1) }
        .take(RECENT_DAYS)
        // Stops where the current streak starts.
        .takeWhile { it in doneDays || it in coveredDays }
        .filter { coveredDays[it] == CoveredDay.FREEZE && it !in shownFreezeDays }
        .sorted()
        .toList()
    val firstDay = freezeDays.firstOrNull() ?: return null
    return HomeBanner.FreezeUsed(
        days = freezeDays,
        savedStreak = streak - doneDays.count { it > firstDay },
    )
}
