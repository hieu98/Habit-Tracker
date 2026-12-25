package com.hdt.habittracker.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

private const val RATE_DAYS = 30L

/**
 * What the detail screen shows on [today]. [doneDays] are the days of this habit only, while
 * [coveredDays] belong to the overall streak and can be from before the habit existed.
 */
data class HabitDetail(
    val habit: Habit,
    val today: LocalDate,
    val streak: Int,
    val bestStreak: Int,
    val doneDays: Set<LocalDate>,
    val coveredDays: Map<LocalDate, CoveredDay> = emptyMap(),
) {
    /** The creation date, unless the user flew west since and already checked in on a day before. */
    val firstDay: LocalDate = (doneDays + habit.createdDate).min()

    /** Null while there is no day to measure: today only counts once it is done. */
    val completionPercent: Int? = completionPercent()

    /** The calendar covers [firstMonth] to [lastMonth]. */
    val firstMonth: YearMonth = YearMonth.from(minOf(firstDay, today))
    val lastMonth: YearMonth = YearMonth.from(today)

    private fun completionPercent(): Int? {
        // After a flight west the last done day can be later than today.
        val lastDay = doneDays.maxOrNull()?.takeIf { it >= today } ?: today.minusDays(1)
        val dayCount = minOf(RATE_DAYS, ChronoUnit.DAYS.between(firstDay, lastDay) + 1)
        if (dayCount <= 0) return null
        val doneCount = doneDays.count { it > lastDay.minusDays(dayCount) }
        return (doneCount * 100.0 / dayCount).roundToInt()
    }
}
