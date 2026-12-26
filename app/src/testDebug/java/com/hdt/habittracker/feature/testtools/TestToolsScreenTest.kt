package com.hdt.habittracker.feature.testtools

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.ads.noAds
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.AdNetworkId
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.HabitRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-notnight")
class TestToolsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun startApp() {
        startKoin {
            androidContext(RuntimeEnvironment.getApplication())
            val fakes = module {
                single<DataStore<Preferences>> { InMemoryPreferences() }
                single<HabitRepository> { FakeHabitRepository() }
            }
            modules(appModule, noAds, fakes)
        }
    }

    @After
    fun stopApp() = stopKoin()

    @Test
    fun `the row opens the tools and a network can be picked`() {
        compose.setContent { HabitTrackerTheme { TestToolsEntry() } }

        compose.onNodeWithText("Test tools").performClick()
        compose.onNodeWithText("Firebase is not connected").assertExists()
        compose.onNodeWithText("Pangle only").performScrollTo().performClick()
        compose.waitForIdle()

        val config = GlobalContext.get().get<ConfigRepository>()
        assertEquals(AdNetworkId.PANGLE, runBlocking { config.pickedNetwork() })
        compose.onNodeWithText("free_habit_limit (default)").assertExists()
    }
}
