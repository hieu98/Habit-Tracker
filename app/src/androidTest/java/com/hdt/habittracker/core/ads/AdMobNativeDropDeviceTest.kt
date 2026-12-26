package com.hdt.habittracker.core.ads

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hdt.habittracker.domain.AdFormat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * SPEC-MONETIZATION 3.11 with the real AdMob SDK: a native ad that did not load for one opening of
 * the app is waited for again in the next one of the same process.
 */
@RunWith(AndroidJUnit4::class)
class AdMobNativeDropDeviceTest {

    @Test
    fun aDroppedNativeAdForgetsItsLoadError() = runBlocking {
        val network = AdMobNetwork(InstrumentationRegistry.getInstrumentation().targetContext)
        // No unit of this name exists under the test publisher of Google, so the load fails. It
        // fails without a network too.
        val ad = AdSource("native-drop-test", AdFormat.NATIVE, "ca-app-pub-3940256099942544/0000000000")
        network.initialize()
        network.preload(ad)
        val end = SystemClock.uptimeMillis() + 30_000
        while (!network.hasFailed(ad) && SystemClock.uptimeMillis() < end) SystemClock.sleep(200)
        assertTrue("the load of an unknown ad unit reported no error", network.hasFailed(ad))

        network.drop(ad)

        assertFalse("the error of the dropped ad is still there", network.hasFailed(ad))
    }
}
