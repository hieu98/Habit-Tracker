package com.hdt.habittracker.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/** Cases 01 to 20 are the table in section 3.5 of docs/SPEC.md. */
class StreakCalculatorTest {

    @Test
    fun `case 01 no check-ins`() {
        val result = calculate(emptyList(), dec(3, "20:00"))

        assertStreak(result, streak = 0, freezes = 1)
    }

    @Test
    fun `case 02 three days seen the same evening`() {
        val result = calculate(decemberDays(1..3), dec(3, "20:00"))

        assertStreak(result, streak = 3, freezes = 1)
    }

    @Test
    fun `case 03 streak holds until today ends`() {
        val result = calculate(decemberDays(1..3), dec(4, "23:59"))

        assertStreak(result, streak = 3, freezes = 1)
        assertEquals(emptyMap<LocalDate, CoveredDay>(), result.coveredDays)
    }

    @Test
    fun `case 04 one missed day uses the freeze`() {
        val result = calculate(decemberDays(1..3), dec(5, "00:01"))

        assertStreak(result, streak = 3, freezes = 0)
        assertEquals(mapOf(decDate(4) to CoveredDay.FREEZE), result.coveredDays)
    }

    @Test
    fun `case 05 two missed days lose the streak but keep the freeze`() {
        val result = calculate(decemberDays(1..3), dec(6, "00:01"))

        assertStreak(result, streak = 0, freezes = 1)
        assertEquals(emptyMap<LocalDate, CoveredDay>(), result.coveredDays)
    }

    @Test
    fun `case 06 checking in after a frozen day continues the streak`() {
        val result = calculate(decemberDays(1..3) + checkIn(dec(5, "09:00")), dec(5, "20:00"))

        assertStreak(result, streak = 4, freezes = 0)
    }

    @Test
    fun `case 07 seven days earn a freeze`() {
        val result = calculate(decemberDays(1..7), dec(7, "20:00"))

        assertStreak(result, streak = 7, freezes = 2)
    }

    @Test
    fun `case 08 freezes are capped at two`() {
        val result = calculate(decemberDays(1..14), dec(14, "20:00"))

        assertStreak(result, streak = 14, freezes = 2)
    }

    @Test
    fun `case 09 two freezes cover two missed days`() {
        val result = calculate(decemberDays(1..14), dec(17, "09:00"))

        assertStreak(result, streak = 14, freezes = 0)
        assertEquals(
            mapOf(decDate(15) to CoveredDay.FREEZE, decDate(16) to CoveredDay.FREEZE),
            result.coveredDays,
        )
    }

    @Test
    fun `case 10 day lost flying east is forgiven`() {
        val result = calculate(losAngelesDays, dec(25, "04:00"), TOKYO)

        assertStreak(result, streak = 3, freezes = 1)
        assertEquals(mapOf(decDate(24) to CoveredDay.TRAVEL), result.coveredDays)
    }

    @Test
    fun `case 11 streak holds through the arrival day`() {
        val result = calculate(losAngelesDays, dec(25, "23:59"), TOKYO)

        assertStreak(result, streak = 3, freezes = 1)
    }

    @Test
    fun `case 12 missing the arrival day uses the freeze`() {
        val result = calculate(losAngelesDays, dec(26, "00:01"), TOKYO)

        assertStreak(result, streak = 3, freezes = 0)
        assertEquals(
            mapOf(decDate(24) to CoveredDay.TRAVEL, decDate(25) to CoveredDay.FREEZE),
            result.coveredDays,
        )
    }

    @Test
    fun `case 13 flying west repeats a day without losing anything`() {
        val result = calculate(decemberDays(22..24, zone = TOKYO), dec(23, "12:00"), LOS_ANGELES)

        assertStreak(result, streak = 3, freezes = 1)
    }

    @Test
    fun `case 14 spring clock change is not travel`() {
        val checkIns = (5..7).map { checkIn(LocalDateTime.of(2026, 3, it, 9, 0)) }

        val result = calculate(checkIns, LocalDateTime.of(2026, 3, 9, 9, 0))

        assertStreak(result, streak = 3, freezes = 0)
        assertEquals(mapOf(LocalDate.of(2026, 3, 8) to CoveredDay.FREEZE), result.coveredDays)
    }

    @Test
    fun `case 15 autumn clock change keeps consecutive days`() {
        val checkIns = listOf(
            checkIn(LocalDateTime.of(2026, 10, 31, 9, 0)),
            checkIn(LocalDateTime.of(2026, 11, 1, 9, 0)),
        )

        val result = calculate(checkIns, LocalDateTime.of(2026, 11, 1, 20, 0))

        assertStreak(result, streak = 2, freezes = 1)
    }

    @Test
    fun `case 16 short trip east still uses the freeze`() {
        val result = calculate(decemberDays(1..3, zone = CHICAGO), dec(5, "09:00"), NEW_YORK)

        assertStreak(result, streak = 3, freezes = 0)
        assertEquals(mapOf(decDate(4) to CoveredDay.FREEZE), result.coveredDays)
    }

    @Test
    fun `case 17 missing one habit breaks only that habit`() {
        val habitA = decemberDays(1..4, habitId = HABIT_A)
        val habitB = listOf(1, 2, 4).map { checkIn(dec(it, "10:00"), habitId = HABIT_B) }

        val result = calculate(habitA + habitB, dec(4, "20:00"))

        assertStreak(result, streak = 4, freezes = 1)
        assertEquals(mapOf(HABIT_A to 4, HABIT_B to 1), result.habitStreaks)
    }

    @Test
    fun `case 18 check-ins two minutes apart across midnight are two days`() {
        val checkIns = listOf(checkIn(dec(1, "23:59")), checkIn(dec(2, "00:01")))

        val result = calculate(checkIns, dec(2, "00:02"))

        assertStreak(result, streak = 2, freezes = 1)
    }

    @Test
    fun `case 19 restarting keeps the best streak`() {
        val result = calculate(decemberDays(1..3) + checkIn(dec(8, "09:00")), dec(8, "20:00"))

        assertStreak(result, streak = 1, freezes = 1)
        assertEquals(3, result.best)
    }

    @Test
    fun `case 20 undoing the seventh day takes back its freeze`() {
        val sevenDays = decemberDays(1..7)
        assertStreak(calculate(sevenDays, dec(7, "20:00")), streak = 7, freezes = 2)

        val result = calculate(sevenDays.dropLast(1), dec(7, "20:00"))

        assertStreak(result, streak = 6, freezes = 1)
    }

    @Test
    fun `habit streak continues across covered days without counting them`() {
        val frozen = calculate(decemberDays(1..3) + checkIn(dec(5, "09:00")), dec(5, "20:00"))
        val travelled = calculate(losAngelesDays, dec(25, "04:00"), TOKYO)

        assertEquals(mapOf(HABIT_A to 4), frozen.habitStreaks)
        assertEquals(mapOf(HABIT_A to 3), travelled.habitStreaks)
    }

    @Test
    fun `habit streak is lost once a day passes without it`() {
        val habitA = decemberDays(1..4, habitId = HABIT_A)
        val habitB = decemberDays(1..3, habitId = HABIT_B)

        val sameDay = calculate(habitA + habitB, dec(4, "20:00"))
        val nextDay = calculate(habitA + habitB, dec(5, "09:00"))

        assertEquals(mapOf(HABIT_A to 4, HABIT_B to 3), sameDay.habitStreaks)
        assertEquals(mapOf(HABIT_A to 4, HABIT_B to 0), nextDay.habitStreaks)
    }

    @Test
    fun `habit best streak survives a break`() {
        val result = calculate(decemberDays(1..5) + decemberDays(9..10), dec(10, "20:00"))

        assertEquals(mapOf(HABIT_A to 5), result.habitBestStreaks)
        assertEquals(mapOf(HABIT_A to 2), result.habitStreaks)
    }

    @Test
    fun `habit best streak continues across covered days without counting them`() {
        val frozen = calculate(decemberDays(1..3) + checkIn(dec(5, "09:00")), dec(9, "09:00"))
        val travelled = calculate(
            losAngelesDays + checkIn(dec(25, "09:00"), TOKYO),
            dec(28, "09:00"),
            TOKYO,
        )

        assertEquals(mapOf(HABIT_A to 4), frozen.habitBestStreaks)
        assertEquals(mapOf(HABIT_A to 0), frozen.habitStreaks)
        assertEquals(mapOf(HABIT_A to 4), travelled.habitBestStreaks)
        assertEquals(mapOf(HABIT_A to 0), travelled.habitStreaks)
    }

    @Test
    fun `travel is forgiven from a six hour shift`() {
        val checkIns = listOf(checkIn(dec(1, "09:00"), LOS_ANGELES))

        val fiveHours = calculate(checkIns, dec(3, "09:00"), ZoneId.of("America/Sao_Paulo"))
        val sixHours = calculate(checkIns, dec(3, "09:00"), ZoneId.of("America/Noronha"))

        assertEquals(mapOf(decDate(2) to CoveredDay.FREEZE), fiveHours.coveredDays)
        assertEquals(mapOf(decDate(2) to CoveredDay.TRAVEL), sixHours.coveredDays)
    }

    @Test
    fun `a day with several check-ins departs from the latest and arrives at the earliest`() {
        // Dec 3 starts in Tokyo and repeats in Los Angeles. List order must not matter.
        val repeatedDay = listOf(
            checkIn(dec(3, "20:00"), LOS_ANGELES, HABIT_B),
            checkIn(dec(3, "09:00"), TOKYO, HABIT_A),
        )
        val before = checkIn(dec(1, "09:00"), LOS_ANGELES)

        val result = calculate(repeatedDay + before, dec(5, "09:00"), TOKYO)

        assertEquals(
            mapOf(decDate(2) to CoveredDay.TRAVEL, decDate(4) to CoveredDay.TRAVEL),
            result.coveredDays,
        )
        assertStreak(result, streak = 2, freezes = 1)
    }

    private val losAngelesDays = decemberDays(21..23, time = "23:00", zone = LOS_ANGELES)

    private fun calculate(
        checkIns: List<CheckIn>,
        now: LocalDateTime,
        zone: ZoneId = NEW_YORK,
    ): StreakResult = StreakCalculator.calculate(checkIns, now.atZone(zone).toInstant(), zone)

    private fun assertStreak(result: StreakResult, streak: Int, freezes: Int) {
        assertEquals("streak", streak, result.current)
        assertEquals("freezes", freezes, result.freezes)
    }

    private fun decemberDays(
        days: IntRange,
        time: String = "09:00",
        zone: ZoneId = NEW_YORK,
        habitId: Long = HABIT_A,
    ): List<CheckIn> = days.map { checkIn(dec(it, time), zone, habitId) }

    private fun checkIn(
        at: LocalDateTime,
        zone: ZoneId = NEW_YORK,
        habitId: Long = HABIT_A,
    ) = CheckIn(
        habitId = habitId,
        localDate = at.toLocalDate(),
        zoneId = zone.id,
        instant = at.atZone(zone).toInstant(),
    )

    private fun dec(day: Int, time: String): LocalDateTime =
        decDate(day).atTime(LocalTime.parse(time))

    private fun decDate(day: Int): LocalDate = LocalDate.of(2026, 12, day)

    private companion object {
        const val HABIT_A = 1L
        const val HABIT_B = 2L
        val NEW_YORK: ZoneId = ZoneId.of("America/New_York")
        val CHICAGO: ZoneId = ZoneId.of("America/Chicago")
        val LOS_ANGELES: ZoneId = ZoneId.of("America/Los_Angeles")
        val TOKYO: ZoneId = ZoneId.of("Asia/Tokyo")
    }
}
