package com.hdt.habittracker.core.ads

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.turnOffMonetization
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext

/**
 * SPEC-MONETIZATION 3.5.1 for Pangle: the ad is in the middle of the screen. The SDK centers its ad in
 * the area that the app gives to its activity, so this area has to be in the middle. The creative
 * itself is not measured, because it changes from one load to the next.
 */
@RunWith(AndroidJUnit4::class)
class PangleAdAreaDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    /** Needs the internet. The first load after the app data is cleared can fail with 40060. */
    @Test
    fun pangleInterstitialArea_isInTheMiddleOfTheScreen() {
        val shown = showPangleInterstitial()
        SystemClock.sleep(2_000)

        var top = 0
        var bottom = 0
        var screenHeight = 0
        instrumentation.runOnMainSync {
            val content = shown.findViewById<View>(android.R.id.content)
            val position = IntArray(2).also(content::getLocationOnScreen)
            top = position[1] + content.paddingTop
            bottom = position[1] + content.height - content.paddingBottom
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            shown.windowManager.defaultDisplay.getRealMetrics(metrics)
            screenHeight = metrics.heightPixels
        }

        assertTrue(
            "the ad is not in the middle: its area is rows $top to $bottom, " +
                "center ${(top + bottom) / 2}, screen center ${screenHeight / 2}",
            abs((top + bottom) / 2 - screenHeight / 2) <= screenHeight * 0.015,
        )
    }

    /**
     * SPEC-MONETIZATION 3.5.1: the ad is not cut. While the video plays, Pangle has its call to action
     * button at the bottom, and every text and button of the ad has to be inside the area of the ad.
     */
    @Test
    fun pangleInterstitialTextsAndButtons_areNotCutOff() {
        val shown = showPangleInterstitial()
        SystemClock.sleep(4_000)

        var texts = 0
        val cut = mutableListOf<String>()
        instrumentation.runOnMainSync {
            val content = shown.findViewById<View>(android.R.id.content)
            val position = IntArray(2).also(content::getLocationOnScreen)
            val top = position[1] + content.paddingTop
            val bottom = position[1] + content.height - content.paddingBottom

            fun check(view: View) {
                if (view is TextView && view.isShown && view.height > 0 && view.text.isNotBlank()) {
                    texts++
                    val y = IntArray(2).also(view::getLocationOnScreen)[1]
                    if (y < top || y + view.height > bottom) {
                        cut += "\"${view.text}\" rows $y to ${y + view.height}, area $top to $bottom"
                    }
                }
                if (view is ViewGroup) repeat(view.childCount) { check(view.getChildAt(it)) }
            }
            check(content)
        }

        assertTrue("the ad shows no text to check", texts > 0)
        assertTrue("the ad is cut off: $cut", cut.isEmpty())
    }

    private fun showPangleInterstitial(): Activity {
        val context = instrumentation.targetContext
        // An ad of an earlier run would count for min_gap_ms.
        runBlocking {
            GlobalContext.get().get<DataStore<Preferences>>()
                .edit { it.remove(longPreferencesKey("last_interstitial_at")) }
        }

        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra("no_monetization", false)
                .putExtra("ad_network", "pangle"),
        )

        // Longer than the default total_timeout_ms of 30 seconds plus the start of the activity.
        val end = SystemClock.uptimeMillis() + 40_000
        var ad: Activity? = null
        while (ad == null && SystemClock.uptimeMillis() < end) {
            SystemClock.sleep(200)
            instrumentation.runOnMainSync {
                ad = ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(Stage.RESUMED)
                    .firstOrNull { it.javaClass.name.startsWith("com.bytedance.") }
            }
        }
        return checkNotNull(ad) { "no Pangle ad on the splash" }
    }

    @After
    fun closeActivitiesAndTurnAdsOff() {
        instrumentation.runOnMainSync {
            val monitor = ActivityLifecycleMonitorRegistry.getInstance()
            Stage.entries.filter { it != Stage.DESTROYED }
                .flatMap { monitor.getActivitiesInStage(it) }
                .forEach { it.finish() }
        }
        runBlocking { turnOffMonetization() }
    }
}
