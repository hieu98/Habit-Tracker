package com.hdt.habittracker.utils

import java.util.TimeZone

private const val MILLIS_PER_DAY = 86_400_000L

/** Local calendar day as days since epoch; LocalDate.toEpochDay() needs API 26 and minSdk is 24. */
fun epochDay(
    millis: Long = System.currentTimeMillis(),
    zone: TimeZone = TimeZone.getDefault()
): Long = Math.floorDiv(millis + zone.getOffset(millis), MILLIS_PER_DAY)
