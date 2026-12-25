package com.hdt.habittracker.core.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.hdt.habittracker.R
import com.hdt.habittracker.domain.TimeOfDay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@get:StringRes
val TimeOfDay.label: Int
    get() = when (this) {
        TimeOfDay.MORNING -> R.string.time_of_day_morning
        TimeOfDay.AFTERNOON -> R.string.time_of_day_afternoon
        TimeOfDay.EVENING -> R.string.time_of_day_evening
        TimeOfDay.ANYTIME -> R.string.time_of_day_anytime
    }

@get:DrawableRes
val TimeOfDay.icon: Int
    get() = when (this) {
        TimeOfDay.MORNING -> R.drawable.ic_sunrise
        TimeOfDay.AFTERNOON -> R.drawable.ic_sun
        TimeOfDay.EVENING -> R.drawable.ic_moon
        TimeOfDay.ANYTIME -> R.drawable.ic_clock
    }

internal fun LocalTime.format(is24Hour: Boolean): String =
    format(DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", Locale.US))
