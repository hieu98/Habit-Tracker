package com.hdt.habittracker.core.config

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

interface RemoteValues {
    /** Returns when done, also after an error. */
    suspend fun fetchAndActivate()

    /** Only what came from the server, by key. */
    suspend fun active(): Map<String, String>
}

/** Has no values in a build without `google-services.json`. */
class FirebaseRemoteValues(
    private val context: Context,
    private val minFetchInterval: Duration,
) : RemoteValues {

    private val remoteConfig: FirebaseRemoteConfig? by lazy {
        if (FirebaseApp.getApps(context).isEmpty()) null else FirebaseRemoteConfig.getInstance()
    }

    override suspend fun fetchAndActivate() = withContext(Dispatchers.IO) {
        val remoteConfig = remoteConfig ?: return@withContext
        val settings = FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(minFetchInterval.inWholeSeconds)
            .build()
        suspendCancellableCoroutine { continuation ->
            // The settings are stored in the background. A fetch before that uses the old interval.
            remoteConfig.setConfigSettingsAsync(settings)
                .continueWithTask { remoteConfig.fetchAndActivate() }
                .addOnCompleteListener { continuation.resume(Unit) }
        }
    }

    // Reads a file the first time.
    override suspend fun active(): Map<String, String> = withContext(Dispatchers.IO) {
        remoteConfig?.all.orEmpty()
            .filterValues { it.source == FirebaseRemoteConfig.VALUE_SOURCE_REMOTE }
            .mapValues { (_, value) -> value.asString() }
    }
}
