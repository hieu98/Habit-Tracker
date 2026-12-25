package com.hdt.habittracker.core.ads

import android.util.Log
import com.hdt.habittracker.BuildConfig
import kotlin.time.TimeMark

/** Logcat tag `Ads`, debug builds only. Every line has the time since the splash opened. */
internal object AdLog {

    @Volatile
    var splashStart: TimeMark? = null

    fun step(message: String) {
        if (!BuildConfig.DEBUG) return
        val time = splashStart?.run { "${elapsedNow().inWholeMilliseconds} ms" } ?: "before the splash"
        Log.i("Ads", "$time: $message")
    }
}
