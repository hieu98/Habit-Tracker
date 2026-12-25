package com.hdt.habittracker.core.ads

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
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
import kotlin.math.abs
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
 * In order of name: the first test needs that no ad is loaded yet in this process.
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
        val config = AppConfig().run { copy(adSplash = adSplash.copy(totalTimeoutMs = 3_000)) }

        val isReady = ads.prepareAppOpen(config, TimeSource.Monotonic.markNow())

        assertFalse(isReady)
        assertEquals(
            listOf<AnalyticsEvent>(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, AdSkipReason.TIMEOUT)),
            events.toList(),
        )
    }

    /** Needs the internet. */
    @Test
    fun splashShowsTestAd_onColdStart() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // An ad of an earlier run would count for min_gap_ms.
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

        // Longer than the default total_timeout_ms of 15 seconds plus the start of the activity.
        val end = SystemClock.uptimeMillis() + 25_000
        var isAdShown = false
        while (!isAdShown && SystemClock.uptimeMillis() < end) {
            SystemClock.sleep(200)
            isAdShown = automation.rootInActiveWindow
                ?.findAccessibilityNodeInfosByText("Test Ad").orEmpty().isNotEmpty()
        }

        // Every step with its time since the splash opened.
        val log = shell("logcat -d -v time -b main -s Ads")
        assertTrue("no test ad on the splash. $log", isAdShown)

        // SPEC-MONETIZATION 3.5.1. The ad can still be sliding in.
        SystemClock.sleep(2_000)
        val screen = checkNotNull(automation.takeScreenshot()) { "no screenshot" }
        listOf("top" to 5, "bottom" to screen.height - 6).forEach { (edge, y) ->
            val pixels = (0 until screen.width).map { "#%08X".format(screen.getPixel(it, y)) }
            val color = pixels.groupingBy { it }.eachCount().maxBy { it.value }.key
            assertEquals("not black at the $edge of the ad", "#FF000000", color)
        }

        val content = adContentRows(screen)
        assertTrue("no ad content on the screenshot: $content", content.count() > screen.height / 10)
        val contentCenter = (content.first + content.last + 1) / 2
        val screenCenter = screen.height / 2
        assertTrue(
            "the ad is not in the middle: rows ${content.first} to ${content.last}, " +
                "center $contentCenter, screen center $screenCenter",
            abs(contentCenter - screenCenter) <= screen.height * 0.015,
        )
    }

    /**
     * The tallest run of rows that are mostly not black. The image of a test ad is one such run, while
     * the close button, the `Test Ad` label and the icons of the status bar are too narrow to count.
     */
    private fun adContentRows(screen: Bitmap): IntRange {
        val row = IntArray(screen.width)
        var tallest = IntRange.EMPTY
        var start = -1
        for (y in 0..screen.height) {
            val isContent = y < screen.height && run {
                screen.getPixels(row, 0, screen.width, 0, y, screen.width, 1)
                row.count { maxOf(Color.red(it), Color.green(it), Color.blue(it)) > 24 } > screen.width / 2
            }
            if (isContent && start < 0) start = y
            if (!isContent && start >= 0) {
                if (y - start > tallest.count()) tallest = start until y
                start = -1
            }
        }
        return tallest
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
