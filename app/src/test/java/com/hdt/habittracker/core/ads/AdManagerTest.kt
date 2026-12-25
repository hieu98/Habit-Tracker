package com.hdt.habittracker.core.ads

import android.app.Activity
import android.app.Application
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.domain.AdPlacement
import com.hdt.habittracker.domain.AdSkipReason
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.FakeAnalytics
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AdManagerTest {

    @Test
    fun `an SDK that throws while showing counts as an ad that can not be shown`() = runTest {
        val broken = object : AdNetwork by FakeAdNetwork() {
            override suspend fun show(activity: Activity, ad: AdSource, listener: AdListener) =
                error("broken SDK")
        }
        val analytics = FakeAnalytics()
        val clock = FakeClock(Instant.parse("2027-01-06T17:00:00Z"), ZoneId.of("America/New_York"))
        val ads = AdManager(listOf(broken), InMemoryPreferences(), analytics, clock, backgroundScope)
        val start = testScheduler.timeSource.markNow()
        assertTrue(ads.prepareAppOpen(AppConfig(), start))

        ads.showAppOpen(Robolectric.buildActivity(Activity::class.java).get(), MutableStateFlow(true), start)

        assertEquals(
            listOf(AnalyticsEvent.AdSkip(AdPlacement.APP_OPEN, AdSkipReason.ERROR)),
            analytics.events,
        )
    }
}
