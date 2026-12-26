package com.hdt.habittracker.core.ads

import android.app.Activity
import android.content.Intent
import android.os.ParcelFileDescriptor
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
import com.hdt.habittracker.cancelPlus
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

    /**
     * The ad is also not cut: while the video plays, Pangle has its call to action button at the
     * bottom, and every text and button of the ad has to be inside the area of the ad.
     *
     * One test for both, as a second ad in the same process does not come after the first one was
     * finished while open. Needs the internet. The first load after the app data is cleared can fail
     * with 40060.
     */
    @Test
    fun pangleInterstitial_isInTheMiddleOfTheScreenAndNotCutOff() {
        val shown = showPangleInterstitial()
        SystemClock.sleep(4_000)

        var top = 0
        var bottom = 0
        var screenHeight = 0
        var texts = 0
        val cut = mutableListOf<String>()
        instrumentation.runOnMainSync {
            val content = shown.findViewById<View>(android.R.id.content)
            val position = IntArray(2).also(content::getLocationOnScreen)
            top = position[1] + content.paddingTop
            bottom = position[1] + content.height - content.paddingBottom
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            shown.windowManager.defaultDisplay.getRealMetrics(metrics)
            screenHeight = metrics.heightPixels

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

        assertTrue(
            "the ad is not in the middle: its area is rows $top to $bottom, " +
                "center ${(top + bottom) / 2}, screen center ${screenHeight / 2}",
            abs((top + bottom) / 2 - screenHeight / 2) <= screenHeight * 0.015,
        )
        assertTrue("the ad shows no text to check", texts > 0)
        assertTrue("the ad is cut off: $cut", cut.isEmpty())
    }

    /**
     * Opens the app again only after a load error of the SDK, such as 20001 of the Pangle server: the
     * splash rightly goes on without an ad then. An ad that the app held back fails at once.
     */
    private fun showPangleInterstitial(): Activity {
        // An ad of an earlier run would count for min_gap_ms.
        runBlocking {
            cancelPlus()
            GlobalContext.get().get<DataStore<Preferences>>()
                .edit { it.remove(longPreferencesKey("last_interstitial_at")) }
        }

        var log = ""
        repeat(3) {
            shell("logcat -b main -c")
            openAppUntilAd()?.let { return it }
            log = shell("logcat -d -v time -b main -s Ads")
            check("IllegalStateException: splash-PANGLE-INTERSTITIAL" in log) { "no Pangle ad on the splash. $log" }
        }
        error("Pangle had no ad in 3 starts of the app. $log")
    }

    private fun openAppUntilAd(): Activity? {
        val context = instrumentation.targetContext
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
        return ad
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes().decodeToString() }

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
