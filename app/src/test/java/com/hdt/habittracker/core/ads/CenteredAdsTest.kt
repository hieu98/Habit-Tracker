package com.hdt.habittracker.core.ads

import android.app.Activity
import android.app.Application
import android.os.Looper
import android.view.View
import com.hdt.habittracker.domain.AdFormat
import com.hdt.habittracker.domain.AdNetworkId
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val STATUS_BAR = 64

/** SPEC-MONETIZATION 3.5.1: the area of the ad is in the middle of the screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 35], application = Application::class)
class CenteredAdsTest {

    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val source = AdSource("splash-0", AdFormat.INTERSTITIAL, "unit")
    private val network = OneAdNetwork(scope)
    private val app = Robolectric.buildActivity(Activity::class.java).setup().get()

    @After
    fun stop() = scope.cancel()

    private fun showAd() {
        scope.launch { network.preload(source) }
        scope.launch { network.show(app, source, NoListener) }
    }

    /** Its content starts below the status bar and ends at the bottom of the screen, as on the phone. */
    private fun openAd(): View {
        val ad = Robolectric.buildActivity(Activity::class.java).setup().get()
        val content = ad.findViewById<View>(android.R.id.content)
        (content.parent as View).setPadding(0, STATUS_BAR, 0, 0)
        shadowOf(Looper.getMainLooper()).idle()
        return content
    }

    private fun View.space(): Pair<Int, Int> {
        val top = IntArray(2).also(::getLocationOnScreen)[1]
        val screenHeight = context.resources.displayMetrics.heightPixels
        return top + paddingTop to screenHeight - (top + height - paddingBottom)
    }

    @Test
    fun `an ad has the same space above and below and keeps its size`() {
        val height = openAd().run { height - paddingTop - paddingBottom }
        showAd()

        val ad = openAd()

        assertEquals(STATUS_BAR / 2 to STATUS_BAR / 2, ad.space())
        assertEquals(height, ad.height - ad.paddingTop - ad.paddingBottom)
    }

    @Test
    fun `an area that starts below the cutout only moves`() {
        assertEquals(Placement(shift = -32, padding = 0), placement(before = 64, after = 0, cutBefore = 64, cutAfter = 0))
    }

    @Test
    fun `an area under the cutout gets the size that it has below the cutout`() {
        assertEquals(Placement(shift = 0, padding = 32), placement(before = 0, after = 0, cutBefore = 64, cutAfter = 0))
    }

    @Test
    fun `an activity after the ad is left alone`() {
        showAd()
        network.close()

        assertEquals(STATUS_BAR to 0, openAd().space())
    }
}

private object NoListener : AdListener {
    override fun onShown() = Unit
    override fun onRevenue(value: Double, currency: java.util.Currency) = Unit
}

private class OneAdNetwork(scope: CoroutineScope) : KeptAdNetwork(scope) {

    override val name = AdNetworkId.PANGLE
    private lateinit var finish: (AdResult) -> Unit

    fun close() = finish(AdResult.Shown(rewarded = false))

    override suspend fun initialize() = Unit

    override fun request(ad: AdSource, continuation: CancellableContinuation<Any>) = continuation.loaded(ad, "ad")

    override fun display(loaded: Any, activity: Activity, listener: AdListener, finish: (AdResult) -> Unit) {
        this.finish = finish
    }
}
