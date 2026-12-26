package com.hdt.habittracker.core.ads

import android.app.Activity
import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.FakeAnalytics
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/**
 * SPEC-MONETIZATION 1.2: after the system has killed the process, the app opens the old screen and
 * the splash does not run. The last answer about consent was no, so no SDK may start and nothing
 * may load. The [AdManager] is the one of the app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RestoredProcessConsentTest {

    @After
    fun tearDown() = stopKoin()

    @Test
    fun `without a splash in this process a refused user gets no SDK start and no load`() = runBlocking<Unit> {
        val stored = InMemoryPreferences()
        stored.edit { it[booleanPreferencesKey("can_request_ads")] = false }
        val clock = FakeClock(Instant.parse("2027-01-06T12:00:00Z"), ZoneOffset.UTC)
        val koin = startKoin {
            androidContext(RuntimeEnvironment.getApplication())
            modules(
                appModule,
                module {
                    single<Clock> { clock }
                    single<DataStore<Preferences>> { stored }
                    single<Analytics> { FakeAnalytics() }
                    single { CoroutineScope(Dispatchers.Unconfined) }
                },
            )
        }.koin
        val ads = koin.get<AdManager>()
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        val resumed = MutableStateFlow(false)

        // A change of screen, then a return to the app.
        ads.showBetweenScreens(activity, resumed) { AppConfig() }
        ads.onBackground()
        ads.onForeground(activity, resumed, isInApp = true, isCovered = false) { AppConfig() }
        Thread.sleep(500)

        val started = ShadowLog.getLogsForTag("Ads").map { it.msg }
            .filter { "initialize starts" in it || "preload starts" in it }
        assertEquals(emptyList<String>(), started)
    }
}
