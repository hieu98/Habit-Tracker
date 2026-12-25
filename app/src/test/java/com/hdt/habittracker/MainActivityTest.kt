package com.hdt.habittracker

import android.app.Application
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.core.view.WindowCompat
import com.hdt.habittracker.core.ads.noAds
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MainActivityTest {

    /** The splash screen stays until this has a value. */
    private val storedOnboardingDone = MutableStateFlow<Boolean?>(null)

    private val koin =object : ExternalResource() {
        override fun before() {
            startKoin {
                androidContext(RuntimeEnvironment.getApplication())
                // Room would still be opening its file in the background when the next test starts.
                val withoutDatabase = module {
                    single<HabitRepository> { FakeHabitRepository() }
                    single<CheckInRepository> { FakeCheckInRepository(get()) }
                    single<HomeNoticeRepository> { FakeHomeNoticeRepository() }
                    single<SettingsRepository> { FakeSettingsRepository() }
                    single<OnboardingRepository> {
                        object : OnboardingRepository {
                            override val isDone: Flow<Boolean> = storedOnboardingDone.filterNotNull()

                            override suspend fun setDone() {
                                storedOnboardingDone.value = true
                            }
                        }
                    }
                }
                modules(appModule, noAds, withoutDatabase)
            }
        }

        override fun after() = stopKoin()
    }

    private val compose = createAndroidComposeRule<MainActivity>()

    // Koin has to run before the activity starts.
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(koin).around(compose)

    @Test
    @Config(qualifiers = "notnight")
    fun `navigation bar is transparent with dark icons in light theme`() {
        openHome()

        assertTransparentNavigationBar()
        assertDarkIcons(statusBar = true, navigationBar = true)
    }

    @Test
    @Config(qualifiers = "night")
    fun `navigation bar is transparent with dark icons on a device in dark mode`() {
        openHome()

        assertTransparentNavigationBar()
        assertDarkIcons(statusBar = true, navigationBar = true)
    }

    /** DESIGN screen 01: the splash is yellow, white icons can not be seen on it. */
    @Test
    @Config(qualifiers = "night")
    fun `both system bars have dark icons on the yellow splash in dark mode`() {
        compose.onNodeWithText("Miss a day. Keep your streak.").assertExists()

        assertDarkIcons(statusBar = true, navigationBar = true)
    }

    /** Some phones darken light apps by themselves, unless the theme says no. */
    @Test
    @Config(qualifiers = "night")
    fun `the window is light and refuses the forced dark mode of the phone`() {
        val attributes = compose.activity.obtainStyledAttributes(
            intArrayOf(android.R.attr.isLightTheme, android.R.attr.forceDarkAllowed),
        )

        assertTrue("isLightTheme", attributes.getBoolean(0, false))
        assertFalse("forceDarkAllowed", attributes.getBoolean(1, true))
        attributes.recycle()
    }

    @Test
    @Config(sdk = [30])
    fun `the yellow starting window does not stay behind the app`() {
        compose.runOnIdle {
            val activity = compose.activity
            val background = activity.window.decorView.background as ColorDrawable

            assertNotEquals(activity.getColor(R.color.brand), background.color)
        }
    }

    private fun openHome() {
        storedOnboardingDone.value = true
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("Add your first habit").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Suppress("DEPRECATION")
    private fun assertTransparentNavigationBar() = compose.runOnIdle {
        val window = compose.activity.window
        assertEquals(Color.TRANSPARENT, window.navigationBarColor)
        assertFalse(window.isNavigationBarContrastEnforced)
    }

    private fun assertDarkIcons(statusBar: Boolean, navigationBar: Boolean) = compose.runOnIdle {
        val window = compose.activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        assertEquals("dark status bar icons", statusBar, controller.isAppearanceLightStatusBars)
        assertEquals(
            "dark navigation bar icons",
            navigationBar,
            controller.isAppearanceLightNavigationBars,
        )
    }
}
