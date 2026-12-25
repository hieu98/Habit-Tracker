package com.hdt.habittracker.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Why a day without any check-in did not break the streak. */
enum class CoveredDay { FREEZE, TRAVEL }

/**
 * [current], [best] and [freezes] are about the overall streak.
 *
 * [habitStreaks] (current) and [habitBestStreaks] are keyed by habit id and have no entry for a
 * habit without check-ins.
 */
data class StreakResult(
    val current: Int,
    val best: Int,
    val freezes: Int,
    val coveredDays: Map<LocalDate, CoveredDay>,
    val habitStreaks: Map<Long, Int>,
    val habitBestStreaks: Map<Long, Int>,
)

/** The streak rules of section 3 in docs/SPEC.md. */
object StreakCalculator {

    private const val INITIAL_FREEZES = 1
    private const val MAX_FREEZES = 2
    private const val DAYS_PER_FREEZE = 7

    /**
     * Flights within the US shift a few hours at most and leave nearly a whole day to check in,
     * so only bigger jumps east are forgiven.
     */
    private val MIN_TRAVEL_SHIFT = Duration.ofHours(6)

    /**
     * [checkIns] and [freezeGrants] can be in any order. [zone] is the zone the user is in at [now].
     * A day in [freezeGrants] gives one freeze, usable for the days missed from that day on.
     */
    fun calculate(
        checkIns: List<CheckIn>,
        now: Instant,
        zone: ZoneId,
        freezeGrants: List<LocalDate> = emptyList(),
    ): StreakResult {
        val today = now.atZone(zone).toLocalDate()
        val activeDays = checkIns.groupBy { it.localDate }.toSortedMap()
        val coveredDays = mutableMapOf<LocalDate, CoveredDay>()
        var current = 0
        var best = 0
        var freezes = INITIAL_FREEZES
        var lastCheckIn: CheckIn? = null
        // At most one freeze is given per day.
        val pendingGrants = ArrayDeque(freezeGrants.toSortedSet())

        fun addGrantsUpTo(date: LocalDate) {
            while (pendingGrants.isNotEmpty() && pendingGrants.first() <= date) {
                pendingGrants.removeFirst()
                freezes = minOf(MAX_FREEZES, freezes + 1)
            }
        }

        fun bridgeTo(date: LocalDate, dateZone: ZoneId) {
            val from = lastCheckIn ?: return
            val skipped = daysBetween(from.localDate, date)
            val travelDays = if (isTravel(from, date, dateZone)) 1 else 0
            val travel = skipped.take(travelDays)
            val missed = skipped.drop(travelDays)
            val freezesBefore = freezes
            val grantsBefore = pendingGrants.size
            var isLost = false
            missed.forEach { day ->
                addGrantsUpTo(day)
                if (freezes == 0) isLost = true else freezes--
            }
            if (isLost) {
                // A lost streak takes no freeze, but the grants of the gap are still the user's.
                val granted = grantsBefore - pendingGrants.size
                freezes = minOf(MAX_FREEZES, freezesBefore + granted)
                current = 0
                return
            }
            travel.forEach { coveredDays[it] = CoveredDay.TRAVEL }
            missed.forEach { coveredDays[it] = CoveredDay.FREEZE }
        }

        activeDays.forEach { (date, dayCheckIns) ->
            bridgeTo(date, ZoneId.of(dayCheckIns.minBy { it.instant }.zoneId))
            addGrantsUpTo(date)
            current++
            best = maxOf(best, current)
            if (current % DAYS_PER_FREEZE == 0) freezes = minOf(MAX_FREEZES, freezes + 1)
            lastCheckIn = dayCheckIns.maxBy { it.instant }
        }
        bridgeTo(today, zone)
        // Every grant left has been received, even one dated after today, as after flying west.
        pendingGrants.lastOrNull()?.let(::addGrantsUpTo)

        val habitDates = checkIns.groupBy({ it.habitId }, { it.localDate })
            .mapValues { (_, dates) -> dates.sorted() }

        return StreakResult(
            current = current,
            best = best,
            freezes = freezes,
            coveredDays = coveredDays,
            habitStreaks = habitDates
                .mapValues { (_, dates) -> habitStreak(dates, today, coveredDays.keys) },
            habitBestStreaks = habitDates
                .mapValues { (_, dates) -> habitBestStreak(dates, coveredDays.keys) },
        )
    }

    private fun habitStreak(
        dates: List<LocalDate>,
        today: LocalDate,
        coveredDays: Set<LocalDate>,
    ): Int {
        if (!isUnbroken(dates.last(), today, coveredDays)) return 0
        return 1 + dates.zipWithNext()
            .takeLastWhile { (from, to) -> isUnbroken(from, to, coveredDays) }
            .size
    }

    private fun habitBestStreak(dates: List<LocalDate>, coveredDays: Set<LocalDate>): Int =
        dates.zipWithNext()
            .runningFold(1) { streak, (from, to) ->
                if (isUnbroken(from, to, coveredDays)) streak + 1 else 1
            }
            .max()

    private fun isUnbroken(from: LocalDate, to: LocalDate, coveredDays: Set<LocalDate>): Boolean =
        daysBetween(from, to).all { it in coveredDays }

    /** Uses the real offsets of both moments, so a one hour clock change never counts as travel. */
    private fun isTravel(from: CheckIn, date: LocalDate, dateZone: ZoneId): Boolean {
        val fromOffset = ZoneId.of(from.zoneId).rules.getOffset(from.instant)
        val toOffset = date.atStartOfDay(dateZone).offset
        val shiftEast = (toOffset.totalSeconds - fromOffset.totalSeconds).toLong()
        return shiftEast >= MIN_TRAVEL_SHIFT.seconds
    }

    /** Days strictly between the two. Empty when [to] is not after [from], as when flying west. */
    private fun daysBetween(from: LocalDate, to: LocalDate): List<LocalDate> =
        generateSequence(from.plusDays(1)) { it.plusDays(1) }.takeWhile { it < to }.toList()
}
