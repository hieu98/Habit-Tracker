package com.hdt.habittracker.core.ads

import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.libraries.ads.mobile.sdk.nativead.MediaView
import com.hdt.habittracker.R
import com.hdt.habittracker.core.config.AppConfig
import java.util.Currency
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** SPEC-MONETIZATION 3.9: the text of the native ad follows the theme, so it is Figtree. */
@RunWith(AndroidJUnit4::class)
class AdMobNativeFontDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val listener = object : AdListener {
        override fun onShown() = Unit
        override fun onRevenue(value: Double, currency: Currency) = Unit
    }

    /** Needs the internet. */
    @Test
    fun everyTextOfTheNativeAdUsesTheFontOfTheApp() {
        val network = AdMobNetwork(context)
        val ads = AppConfig().adNativeOnboarding.steps.mapIndexed { index, step ->
            AdSource("native-font-test-$index", step.format, step.adUnit)
        }
        val content = runBlocking {
            network.initialize()
            // One unit can have no ad for a while, so the next one is asked, as in the app.
            val loaded = ads.firstNotNullOfOrNull { ad ->
                network.preload(ad)
                val end = SystemClock.uptimeMillis() + 30_000
                while (!network.isReady(ad) && SystemClock.uptimeMillis() < end) SystemClock.sleep(200)
                network.takeNative(ad, listener)
            }
            checkNotNull(loaded) {
                "no native test ad in 30 seconds per unit: ${ads.map { "${it.adUnit}: ${network.loadError(it)}" }}"
            }
        }

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val texts = content.view(context, NativeStyle(-16777216, -12303292, -1, -3355444)).texts()
            // Label, headline, body and button.
            assertTrue("texts of the ad: ${texts.map { it.text }}", texts.size >= 4)

            // Compared by the width of a sample, as two objects of one font need not be equal.
            val figtree = listOf(
                R.font.figtree_medium,
                R.font.figtree_semibold,
                R.font.figtree_bold,
                R.font.figtree_extrabold,
                R.font.figtree_black,
            ).map { width(context.resources.getFont(it)) }
            assertNotEquals(figtree.first(), width(Typeface.DEFAULT))
            val others = texts.filter { width(it.typeface) !in figtree }.map { it.text.toString() }
            assertTrue("not in Figtree: $others", others.isEmpty())
            content.destroy()
        }
        runBlocking { ads.forEach { network.drop(it) } }
    }

    private fun width(typeface: Typeface?) = Paint().run {
        this.typeface = typeface
        textSize = 100f
        measureText("Install now 0123456789 Wmil")
    }

    /** Without what the SDK draws inside the media. */
    private fun View.texts(): List<TextView> = when {
        this is MediaView -> emptyList()
        this is TextView -> listOf(this).filter { it.text.isNotBlank() }
        this is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        else -> emptyList()
    }
}
