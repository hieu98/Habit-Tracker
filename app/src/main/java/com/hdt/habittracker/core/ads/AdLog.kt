package com.hdt.habittracker.core.ads

import android.util.Log
import com.hdt.habittracker.BuildConfig
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.AdNetworkId
import kotlin.time.TimeMark

private const val RESULTS_KEPT = 20

/** Logcat tag `Ads`, debug builds only. Every line has the time since the splash opened. */
internal object AdLog {

    @Volatile
    var splashStart: TimeMark? = null

    private val results = ArrayDeque<String>()

    /** A load or a show of one ad, also kept for the test tools. Debug builds only. */
    fun result(network: AdNetworkId, format: AdFormat, result: String) {
        if (!BuildConfig.DEBUG) return
        val line = "${network.name} ${format.name}: $result"
        step(line)
        synchronized(results) {
            results.addLast(line)
            if (results.size > RESULTS_KEPT) results.removeFirst()
        }
    }

    /** The newest first. */
    fun recent(): List<String> = synchronized(results) { results.reversed() }

    fun step(message: String) {
        if (!BuildConfig.DEBUG) return
        val time = splashStart?.run { "${elapsedNow().inWholeMilliseconds} ms" } ?: "before the splash"
        Log.i("Ads", "$time: $message")
    }
}
