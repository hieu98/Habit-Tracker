package com.hdt.habittracker.core.time

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * Reads the device's zone on every call. [Clock.systemDefaultZone] would keep the zone it was
 * created with and date check-ins wrongly after a flight.
 */
class DeviceClock : Clock() {

    override fun instant(): Instant = Instant.now()

    override fun getZone(): ZoneId = ZoneId.systemDefault()

    override fun withZone(zone: ZoneId): Clock = system(zone)
}
