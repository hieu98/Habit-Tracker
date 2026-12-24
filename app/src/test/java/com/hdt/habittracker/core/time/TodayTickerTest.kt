package com.hdt.habittracker.core.time

import android.app.Application
import android.content.Intent
import android.os.Looper
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Asserts on the latest date only: the spec does not say whether an unchanged date may be
 * emitted again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TodayTickerTest {

    @Test
    fun `emits the current local date as soon as it is collected`() = runTest {
        // Already Dec 4 in UTC, still Dec 3 in New York.
        val clock = clockAt("2026-12-04T03:00:00Z", NEW_YORK)

        val dates = collectToday(clock)

        assertEquals(listOf(date("2026-12-03")), dates)
    }

    @Test
    fun `keeps the date one second before midnight`() = runTest {
        val dates = collectToday(clockAt("2026-12-04T04:58:00Z", NEW_YORK)) // 23:58

        advance(1.minutes + 59.seconds)

        assertEquals(date("2026-12-03"), dates.last())
    }

    @Test
    fun `moves to the next date at midnight`() = runTest {
        val dates = collectToday(clockAt("2026-12-04T04:58:00Z", NEW_YORK)) // 23:58

        advance(2.minutes)

        assertEquals(date("2026-12-04"), dates.last())
    }

    @Test
    fun `keeps moving on every following midnight`() = runTest {
        val dates = collectToday(clockAt("2026-12-30T17:00:00Z", NEW_YORK)) // 12:00

        advance(3.days)

        assertEquals(
            listOf(date("2026-12-30"), date("2026-12-31"), date("2027-01-01"), date("2027-01-02")),
            dates.distinct(),
        )
    }

    @Test
    fun `moves after 23 hours on the day daylight saving starts`() = runTest {
        val dates = collectToday(clockAt("2026-03-08T05:00:00Z", NEW_YORK)) // 00:00

        advance(23.hours)

        assertEquals(date("2026-03-09"), dates.last())
    }

    @Test
    fun `moves after 25 hours on the day daylight saving ends`() = runTest {
        val dates = collectToday(clockAt("2026-11-01T04:00:00Z", NEW_YORK)) // 00:00

        advance(24.hours + 59.minutes)
        assertEquals(date("2026-11-01"), dates.last())

        advance(1.minutes)
        assertEquals(date("2026-11-02"), dates.last())
    }

    @Test
    fun `moves forward when the time zone changes from Los Angeles to Tokyo`() = runTest {
        val clock = clockAt("2026-12-23T20:00:00Z", LOS_ANGELES)
        val dates = collectToday(clock)
        assertEquals(date("2026-12-23"), dates.last())

        clock.zoneId = TOKYO
        broadcast(Intent.ACTION_TIMEZONE_CHANGED)

        assertEquals(date("2026-12-24"), dates.last())
    }

    @Test
    fun `moves back when the time zone changes from Tokyo to Los Angeles`() = runTest {
        val clock = clockAt("2026-12-23T20:00:00Z", TOKYO)
        val dates = collectToday(clock)
        assertEquals(date("2026-12-24"), dates.last())

        clock.zoneId = LOS_ANGELES
        broadcast(Intent.ACTION_TIMEZONE_CHANGED)

        assertEquals(date("2026-12-23"), dates.last())
    }

    @Test
    fun `uses midnight of the new zone when the zone changes within the same date`() = runTest {
        val clock = clockAt("2026-12-23T20:00:00Z", LOS_ANGELES) // 12:00, 15:00 in New York
        val dates = collectToday(clock)

        clock.zoneId = NEW_YORK
        broadcast(Intent.ACTION_TIMEZONE_CHANGED)
        assertEquals(date("2026-12-23"), dates.last())

        advance(9.hours)
        assertEquals(date("2026-12-24"), dates.last())
    }

    @Test
    fun `moves forward when the device time is set to a later day`() = runTest {
        val clock = clockAt("2026-12-03T17:00:00Z", NEW_YORK)
        val dates = collectToday(clock)

        clock.shiftBy(Duration.ofDays(2))
        broadcast(Intent.ACTION_TIME_CHANGED)

        assertEquals(date("2026-12-05"), dates.last())
    }

    @Test
    fun `moves back when the device time is set to an earlier day`() = runTest {
        val clock = clockAt("2026-12-03T17:00:00Z", NEW_YORK)
        val dates = collectToday(clock)

        clock.shiftBy(Duration.ofDays(-1))
        broadcast(Intent.ACTION_TIME_CHANGED)

        assertEquals(date("2026-12-02"), dates.last())
    }

    @Test
    fun `uses the new midnight when the device time changes within the same date`() = runTest {
        val clock = clockAt("2026-12-03T17:00:00Z", NEW_YORK) // 12:00
        val dates = collectToday(clock)

        clock.shiftBy(Duration.ofHours(11)) // 23:00
        broadcast(Intent.ACTION_TIME_CHANGED)
        assertEquals(date("2026-12-03"), dates.last())

        advance(1.hours)
        assertEquals(date("2026-12-04"), dates.last())
    }

    // Returning to the foreground collects the flow again.
    @Test
    fun `emits the current date first when collected again on a later day`() = runTest {
        val ticker = ticker(clockAt("2026-12-03T17:00:00Z", NEW_YORK))
        assertEquals(date("2026-12-03"), ticker.today.first())

        advance(2.days)

        assertEquals(date("2026-12-05"), ticker.today.first())
    }

    private fun ticker(clock: Clock) = TodayTicker(RuntimeEnvironment.getApplication(), clock)

    private fun TestScope.collectToday(clock: Clock): List<LocalDate> {
        val dates = mutableListOf<LocalDate>()
        backgroundScope.launch { ticker(clock).today.collect { dates += it } }
        runCurrent()
        return dates
    }

    private fun TestScope.advance(duration: kotlin.time.Duration) {
        advanceTimeBy(duration)
        runCurrent()
    }

    private fun TestScope.broadcast(action: String) {
        RuntimeEnvironment.getApplication().sendBroadcast(Intent(action))
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
    }

    private fun TestScope.clockAt(start: String, zone: ZoneId) =
        VirtualClock(testScheduler, Instant.parse(start), zone)

    private fun date(text: String): LocalDate = LocalDate.parse(text)

    /** Moves together with the virtual time of the test, like a device clock with real time. */
    private class VirtualClock(
        private val scheduler: TestCoroutineScheduler,
        private var start: Instant,
        var zoneId: ZoneId,
    ) : Clock() {

        fun shiftBy(duration: Duration) {
            start = start.plus(duration)
        }

        override fun instant(): Instant = start.plusMillis(scheduler.currentTime)

        override fun getZone(): ZoneId = zoneId

        override fun withZone(zone: ZoneId): Clock = VirtualClock(scheduler, start, zone)
    }

    private companion object {
        val NEW_YORK: ZoneId = ZoneId.of("America/New_York")
        val LOS_ANGELES: ZoneId = ZoneId.of("America/Los_Angeles")
        val TOKYO: ZoneId = ZoneId.of("Asia/Tokyo")
    }
}
