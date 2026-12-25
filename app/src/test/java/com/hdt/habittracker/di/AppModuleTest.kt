package com.hdt.habittracker.di

import android.app.Application
import android.content.Context
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.feature.splash.SplashViewModel
import java.time.Clock
import java.time.ZoneId
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.Koin
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinApplication
import org.koin.test.verify.definition
import org.koin.test.verify.injectedParameters
import org.koin.test.verify.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppModuleTest {

    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun `every declared dependency is provided`() {
        appModule.verify(
            extraTypes = listOf(Context::class),
            // Passed by hand: the ads SDKs, the build type, and the extra of the intent.
            injections = injectedParameters(
                definition<AdManager>(List::class, CoroutineScope::class),
                definition<ConfigRepository>(Boolean::class),
                definition<SplashViewModel>(Boolean::class),
            ),
        )
    }

    // verify() cannot look inside a definition bound to an interface, so build the real graph too.
    @Test
    fun `both repositories can be created`() = withKoin { koin ->
        assertNotNull(koin.get<HabitRepository>())
        assertNotNull(koin.get<CheckInRepository>())
    }

    // Clock.systemDefaultZone() keeps the zone it was created with, which would date
    // check-ins wrongly after a flight.
    @Test
    fun `provided clock follows the device when its time zone changes`() = withKoin { koin ->
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            val clock = koin.get<Clock>()
            assertEquals(ZoneId.of("America/Los_Angeles"), clock.zone)

            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
            assertEquals(ZoneId.of("Asia/Tokyo"), clock.zone)
        } finally {
            TimeZone.setDefault(original)
        }
    }

    private fun withKoin(block: (Koin) -> Unit) {
        val app = koinApplication {
            androidContext(RuntimeEnvironment.getApplication())
            modules(appModule)
        }
        try {
            block(app.koin)
        } finally {
            app.close()
        }
    }
}
