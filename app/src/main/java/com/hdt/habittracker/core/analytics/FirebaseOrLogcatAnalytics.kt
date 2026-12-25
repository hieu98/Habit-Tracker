package com.hdt.habittracker.core.analytics

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.UserProperty

private const val TAG = "Analytics"

/** Writes to Logcat in a build without `google-services.json`. */
class FirebaseOrLogcatAnalytics(private val context: Context) : Analytics {

    private val firebase: FirebaseAnalytics? by lazy {
        if (FirebaseApp.getApps(context).isEmpty()) null else FirebaseAnalytics.getInstance(context)
    }

    override fun log(event: AnalyticsEvent) {
        firebase?.logEvent(event.name, event.params.toBundle())
            ?: Log.i(TAG, "${event.name} ${event.params}")
    }

    override fun set(property: UserProperty) {
        firebase?.setUserProperty(property.name, property.value)
            ?: Log.i(TAG, "user property ${property.name}=${property.value}")
    }
}

/** Firebase takes only String, Long and Double, so true becomes 1 and false 0. */
internal fun Map<String, Any>.toBundle() = Bundle().also { bundle ->
    forEach { (key, value) ->
        when (value) {
            is Boolean -> bundle.putLong(key, if (value) 1 else 0)
            is Int -> bundle.putLong(key, value.toLong())
            is Long -> bundle.putLong(key, value)
            is Double -> bundle.putDouble(key, value)
            else -> bundle.putString(key, value.toString())
        }
    }
}
