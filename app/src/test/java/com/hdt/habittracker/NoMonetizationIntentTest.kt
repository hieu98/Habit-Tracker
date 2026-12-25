package com.hdt.habittracker

import android.app.Application
import android.content.Intent
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.hdt.habittracker.core.ads.noAds
import com.hdt.habittracker.core.config.AppConfig
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.SettingsRepository
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import org.junit.Rule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

/** SPEC-MONETIZATION section 7: the debug build takes `no_monetization` from the intent. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NoMonetizationIntentTest {

    private val monetizationOff = AppConfig(adsEnabled = false, paywallEnabled = false)

    /** Stays between two starts of the app, like the file on a phone. */
    private val savedOnPhone = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
            transform(data.value).also { data.value = it }
    }

    private class FakeRemoteValues : RemoteValues {
        var fetched = false

        override suspend fun fetchAndActivate() {
            fetched = true
        }

        override suspend fun active() = emptyMap<String, String>()
    }

    /** A frame clock of its own for each test. Without it the frames stop after the first one. */
    @get:Rule
    val compose = createEmptyComposeRule()

    @After
    fun tearDown() = stopKoin()

    @Test
    fun `the extra turns ads and the paywall off in the same start`() {
        assertEquals(monetizationOff, configAfterStart(noMonetization = true))
    }

    @Test
    fun `a start without the extra keeps them off`() {
        configAfterStart(noMonetization = true)

        assertEquals(monetizationOff, configAfterStart(noMonetization = null))
    }

    @Test
    fun `the extra set to false turns them on again`() {
        configAfterStart(noMonetization = true)

        assertEquals(AppConfig(), configAfterStart(noMonetization = false))
    }

    /** A new process each time: nothing but [savedOnPhone] is kept. */
    private fun configAfterStart(noMonetization: Boolean?): AppConfig {
        stopKoin()
        val remote = FakeRemoteValues()
        val fakes = module {
            single<HabitRepository> { FakeHabitRepository() }
            single<CheckInRepository> { FakeCheckInRepository(get()) }
            single<HomeNoticeRepository> { FakeHomeNoticeRepository() }
            single<SettingsRepository> { FakeSettingsRepository() }
            single<OnboardingRepository> { FakeOnboardingRepository() }
            single<DataStore<Preferences>> { savedOnPhone }
            single<RemoteValues> { remote }
        }
        val koin = startKoin {
            androidContext(RuntimeEnvironment.getApplication())
            modules(appModule, noAds, fakes)
        }.koin

        val intent = Intent(RuntimeEnvironment.getApplication(), MainActivity::class.java)
        if (noMonetization != null) intent.putExtra("no_monetization", noMonetization)
        return Robolectric.buildActivity(MainActivity::class.java, intent).use { activity ->
            activity.setup()
            // The load starts after the first frames of the splash.
            compose.waitForIdle()
            assertTrue("the splash screen loads the config", remote.fetched)
            runBlocking { koin.get<ConfigRepository>().current() }
        }
    }
}
