package com.hdt.habittracker.domain

import com.hdt.habittracker.domain.CoveredDay.FREEZE
import com.hdt.habittracker.domain.CoveredDay.TRAVEL
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeBannerTest {

    /** A Wednesday. */
    private val today = LocalDate.of(2027, 1, 6)

    @Test
    fun `no banner without a missed day or before the first check-in`() {
        assertNull(home(streak = 2, done = setOf(2, 1)).banner())
        assertNull(home(streak = 0, done = emptySet()).banner())
    }

    @Test
    fun `a freeze used yesterday`() {
        val home = home(streak = 2, done = setOf(3, 2), covered = mapOf(1 to FREEZE))

        assertEquals(HomeBanner.FreezeUsed(listOf(daysAgo(1)), savedStreak = 2), home.banner())
    }

    @Test
    fun `check-ins after the missed day do not change the streak that was saved`() {
        val home = home(streak = 4, done = setOf(4, 3, 1, 0), covered = mapOf(2 to FREEZE))

        assertEquals(HomeBanner.FreezeUsed(listOf(daysAgo(2)), savedStreak = 2), home.banner())
    }

    @Test
    fun `two missed days are in one banner in order`() {
        val home = home(streak = 7, done = setOf(4, 3), covered = mapOf(2 to FREEZE, 1 to FREEZE))

        assertEquals(
            HomeBanner.FreezeUsed(listOf(daysAgo(2), daysAgo(1)), savedStreak = 7),
            home.banner(),
        )
    }

    @Test
    fun `a day that was shown before is left out`() {
        val home = home(streak = 7, done = setOf(4, 3), covered = mapOf(2 to FREEZE, 1 to FREEZE))

        assertEquals(
            HomeBanner.FreezeUsed(listOf(daysAgo(1)), savedStreak = 7),
            home.banner(shownFreezeDays = setOf(daysAgo(2))),
        )
        assertNull(home.banner(shownFreezeDays = setOf(daysAgo(2), daysAgo(1))))
    }

    @Test
    fun `a day saved by travel is not a freeze`() {
        assertNull(home(streak = 1, done = setOf(2), covered = mapOf(1 to TRAVEL)).banner())
    }

    @Test
    fun `a freeze of an earlier streak saved nothing that is left`() {
        // Missed days 3 and 2 broke the streak after the freeze on day 5.
        val home = home(streak = 1, done = setOf(6, 4, 1), covered = mapOf(5 to FREEZE))

        assertNull(home.banner())
    }

    @Test
    fun `a freeze a week ago is old news`() {
        val home = home(streak = 7, done = setOf(8, 6, 5, 4, 3, 2, 1), covered = mapOf(7 to FREEZE))

        assertNull(home.banner())
    }

    @Test
    fun `a lost streak shows the best one until it is closed`() {
        val home = home(streak = 0, best = 12, done = setOf(5, 4))

        assertEquals(HomeBanner.StreakLost(best = 12, lastDay = daysAgo(4)), home.banner())
        assertNull(home.banner(closedLostStreaks = setOf(daysAgo(4))))
        // Closing an earlier one does not hide this one.
        assertEquals(
            HomeBanner.StreakLost(best = 12, lastDay = daysAgo(4)),
            home.banner(closedLostStreaks = setOf(daysAgo(5))),
        )
    }

    private fun home(
        streak: Int,
        done: Set<Int>,
        covered: Map<Int, CoveredDay> = emptyMap(),
        best: Int = streak,
    ) = Home(
        date = today,
        groups = emptyList(),
        streak = streak,
        bestStreak = best,
        doneDays = done.map(::daysAgo).toSet(),
        coveredDays = covered.mapKeys { daysAgo(it.key) },
    )

    private fun daysAgo(days: Int): LocalDate = today.minusDays(days.toLong())
}
