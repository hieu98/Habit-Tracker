package com.hdt.habittracker.core.ads

import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.AdPlacement
import com.hdt.habittracker.domain.AdSkipReason
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.UserProperty
import com.hdt.habittracker.turnOffMonetization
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.koin.core.context.GlobalContext

/**
 * SPEC-MONETIZATION 3.5 with the real AdMob SDK, which the fake network can not stand in for.
 * In order of name: the SDK starts once per process, and the first test needs it not started.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AdMobStartDeviceTest {

    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation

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

    /** Needs the internet. The first start of AdMob in this process, like a cold start of the app. */
    @Test
    fun splashShowsTestAd_onColdStart() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // An ad of an earlier run would count for inter_min_gap_sec.
        runBlocking {
            GlobalContext.get().get<DataStore<Preferences>>()
                .edit { it.remove(longPreferencesKey("last_interstitial_at")) }
        }
        shell("logcat -b main -c")

        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra("no_monetization", false),
        )

        // Longer than the default splash_max_ms of 8 seconds plus the start of the activity.
        val end = SystemClock.uptimeMillis() + 15_000
        var isAdShown = false
        while (!isAdShown && SystemClock.uptimeMillis() < end) {
            SystemClock.sleep(200)
            isAdShown = automation.rootInActiveWindow
                ?.findAccessibilityNodeInfosByText("Test Ad").orEmpty().isNotEmpty()
        }

        // "not ready" is logged until the SDK has started: the first and last line tell how long it took.
        val log = shell("logcat -d -v time -b main -s Ads").lines().filter { "not ready" in it }
        assertTrue(
            "no test ad on the splash. First: ${log.firstOrNull()} Last: ${log.lastOrNull()}",
            isAdShown,
        )
    }

    @After
    fun closeActivitiesAndTurnAdsOff() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val monitor = ActivityLifecycleMonitorRegistry.getInstance()
            Stage.entries.filter { it != Stage.DESTROYED }
                .flatMap { monitor.getActivitiesInStage(it) }
                .forEach { it.finish() }
        }
        runBlocking { turnOffMonetization() }
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
            .use { it.readBytes().decodeToString() }
}
