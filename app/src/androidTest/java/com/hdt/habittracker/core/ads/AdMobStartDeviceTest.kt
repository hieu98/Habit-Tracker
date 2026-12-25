package com.hdt.habittracker.core.ads

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.AdPlacement
import com.hdt.habittracker.domain.AdSkipReason
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.UserProperty
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.CoroutineContext
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/** SPEC-MONETIZATION 3.5 with the real AdMob SDK, which the fake network can not stand in for. */
@RunWith(AndroidJUnit4::class)
class AdMobStartDeviceTest {

    /** The start of the SDK is requested but never gets its turn, like on a very slow phone. */
    private val neverRuns = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) = Unit
    }

    private val events = CopyOnWriteArrayList<AnalyticsEvent>()
    private val analytics = object : Analytics {
        override fun log(event: AnalyticsEvent) {
            events += event
        }

        override fun set(property: UserProperty) = Unit
    }

    private val preferences = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
            transform(data.value).also { data.value = it }
    }

    @Test
    fun splashEndsWithoutAd_whenAdMobIsNotInitializedInTime() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ads = AdManager(
            networks = listOf(AdMobNetwork(context)),
            dataStore = preferences,
            analytics = analytics,
            clock = Clock.fixed(Instant.parse("2027-01-06T17:00:00Z"), ZoneOffset.UTC),
            scope = CoroutineScope(neverRuns),
        )
        val config = AppConfig(adNetworkOrder = listOf(AdNetworkId.ADMOB), splashMaxMs = 3_000)

        val isReady = ads.prepareAppOpen(config, TimeSource.Monotonic.markNow())

        assertFalse(isReady)
        assertEquals(
            listOf<AnalyticsEvent>(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, AdSkipReason.TIMEOUT)),
            events.toList(),
        )
    }
}
