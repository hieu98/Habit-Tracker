package com.hdt.habittracker.data

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** A clock that only moves when a test sets [now] or [zoneId]. */
class FakeClock(var now: Instant, var zoneId: ZoneId) : Clock() {

    override fun instant(): Instant = now

    override fun getZone(): ZoneId = zoneId

    override fun withZone(zone: ZoneId): Clock = FakeClock(now, zone)
}
