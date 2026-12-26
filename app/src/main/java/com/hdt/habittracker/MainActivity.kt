package com.hdt.habittracker

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.network.InternetGate
import com.hdt.habittracker.feature.nointernet.NoInternetDialog
import com.hdt.habittracker.core.notification.Reminders
import com.hdt.habittracker.core.paywall.Paywall
import com.hdt.habittracker.feature.paywall.PaywallScreen
import com.hdt.habittracker.core.theme.HabitTrackerTheme
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.CheckoutChoice
import com.hdt.habittracker.domain.HabitTemplate
import com.hdt.habittracker.domain.MockCheckout
import com.hdt.habittracker.feature.paywall.MockPurchaseDialog
import com.hdt.habittracker.domain.ScreenName
import com.hdt.habittracker.feature.archive.ArchivedHabitsScreen
import com.hdt.habittracker.feature.habitdetail.HabitDetailScreen
import com.hdt.habittracker.feature.habitdetail.HabitRemoval
import com.hdt.habittracker.feature.habitform.HabitFormScreen
import com.hdt.habittracker.feature.habitform.NEW_HABIT_ID
import com.hdt.habittracker.feature.home.HomeScreen
import com.hdt.habittracker.feature.onboarding.OnboardingScreen
import com.hdt.habittracker.feature.settings.SettingsScreen
import com.hdt.habittracker.feature.splash.SplashScreen
import com.hdt.habittracker.feature.templates.TemplatesScreen
import java.io.Serializable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The theme in the manifest is only for the yellow window before the first frame.
        setTheme(R.style.Theme_HabitTracker)
        super.onCreate(savedInstanceState)
        // The app is always light, so the icons are always dark.
        val barStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        // Otherwise the system may draw its own scrim behind the 3 buttons.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        lifecycleScope.launch { get<Reminders>().watch() }
        val noMonetization =
            if (intent.hasExtra(NO_MONETIZATION)) intent.getBooleanExtra(NO_MONETIZATION, false) else null
        // Before the splash reads the config.
        get<ConfigRepository>().onlyNetwork = intent.getStringExtra(AD_NETWORK)
        val analytics = get<Analytics>()
        val isNewStart = savedInstanceState == null
        val ads = get<AdManager>()
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { ads.closeLostAd() } }
        val checkout = get<MockCheckout>()
        val paywall = get<Paywall>()
        if (isNewStart) {
            paywall.dropLeftover()
            // Also the purchase dialog. Does nothing when the user has already answered.
            checkout.answer(CheckoutChoice.CANCEL)
        }
        val gate = get<InternetGate>()
        gate.start(noMonetization)
        setContent {
            HabitTrackerTheme {
                val paywallRequest by paywall.current.collectAsStateWithLifecycle()
                val isCovered = paywallRequest != null
                // Screen readers must not reach what is behind the paywall.
                Box(if (isCovered) Modifier.clearAndSetSemantics {} else Modifier) {
                    AppNavigation(noMonetization, isNewStart, analytics, ads.isAdOpen, paywall)
                }
                paywallRequest?.let { request ->
                    // Its own owner, so that every opening starts with a new ViewModel.
                    key(request) {
                        CompositionLocalProvider(
                            LocalViewModelStoreOwner provides rememberViewModelStoreOwner(),
                        ) {
                            PaywallScreen()
                        }
                    }
                }
                // Above every screen: the purchase goes on when the user leaves the one that began it.
                MockPurchaseDialog(checkout)
                // The last one, so that it lies above every other window.
                val isBlocked by gate.isBlocked.collectAsStateWithLifecycle()
                if (isBlocked == true) NoInternetDialog(onTryAgain = gate::recheck)
            }
        }
    }
}

/** For tests on a device: turns ads and the paywall off or on. Release builds ignore it. */
private const val NO_MONETIZATION = "no_monetization"

/** To try one network. Release builds ignore it. */
private const val AD_NETWORK = "ad_network"

/** [Serializable] so that it fits in the saved state of the activity. */
private sealed interface Screen : Serializable {
    data object Splash : Screen
    data object Onboarding : Screen

    /** [archivedHabitId] is part of the screen, so that going anywhere else drops the snackbar. */
    data class Home(val archivedHabitId: Long? = null) : Screen
    data object Settings : Screen
    data object Archive : Screen
    data object Templates : Screen
    data class Detail(val habitId: Long) : Screen
    data class Form(val habitId: Long, val template: HabitTemplate? = null) : Screen
}

private val Screen.analyticsName: ScreenName
    get() = when (this) {
        Screen.Splash -> ScreenName.SPLASH
        Screen.Onboarding -> ScreenName.ONBOARDING
        is Screen.Home -> ScreenName.HOME
        Screen.Settings -> ScreenName.SETTINGS
        Screen.Archive -> ScreenName.ARCHIVE
        Screen.Templates -> ScreenName.TEMPLATES
        is Screen.Detail -> ScreenName.HABIT_DETAIL
        is Screen.Form -> ScreenName.HABIT_FORM
    }

@Composable
private fun AppNavigation(
    noMonetization: Boolean?,
    isNewStart: Boolean,
    analytics: Analytics,
    isAdOpen: Flow<Boolean>,
    paywall: Paywall,
) {
    val scope = rememberCoroutineScope()
    // Every screen has one fixed parent, so there is no back stack. Move to Navigation 3
    // once a screen can be reached from two places, it needs a new dependency.
    var screen by rememberSaveable { mutableStateOf<Screen>(Screen.Splash) }
    // Keeps the scroll position, the open tab and the month while the form is open.
    val stateHolder = rememberSaveableStateHolder()
    // Saved, so that turning the phone does not count as another view.
    var loggedScreen by rememberSaveable { mutableStateOf<ScreenName?>(null) }
    LaunchedEffect(screen.analyticsName) {
        // The screen after the splash opens behind the ad.
        isAdOpen.first { !it }
        // Home after the onboarding opens behind the paywall.
        paywall.current.first { it == null }
        val name = screen.analyticsName
        if (name != loggedScreen) analytics.log(AnalyticsEvent.ScreenView(name))
        loggedScreen = name
    }
    when (val current = screen) {
        Screen.Splash -> SplashScreen(
            onLoaded = { onboardingDone ->
                screen = if (onboardingDone) Screen.Home() else Screen.Onboarding
            },
            noMonetization = noMonetization,
            isNewStart = isNewStart,
        )
        Screen.Onboarding -> OnboardingScreen(
            onFinished = { skipped ->
                scope.launch {
                    // Before Home, so that Home is not seen first.
                    if (!skipped) paywall.showAfterOnboarding()
                    screen = Screen.Home()
                }
            },
        )
        is Screen.Home -> stateHolder.SaveableStateProvider("home") {
            HomeScreen(
                archivedHabitId = current.archivedHabitId,
                onArchivedShown = { screen = Screen.Home() },
                onAddHabit = {
                    // Every visit from Home starts on the first tab.
                    stateHolder.removeState("templates")
                    screen = Screen.Templates
                },
                onOpenHabit = {
                    // Every visit from Home starts on the current month.
                    stateHolder.removeState("detail")
                    screen = Screen.Detail(it)
                },
                onOpenSettings = { screen = Screen.Settings },
            )
        }
        Screen.Settings -> SettingsScreen(
            onOpenArchive = { screen = Screen.Archive },
            onBack = { screen = Screen.Home() },
        )
        Screen.Archive -> ArchivedHabitsScreen(onBack = { screen = Screen.Settings })
        Screen.Templates -> stateHolder.SaveableStateProvider("templates") {
            TemplatesScreen(
                onWriteOwn = { screen = Screen.Form(NEW_HABIT_ID) },
                onSelect = { screen = Screen.Form(NEW_HABIT_ID, it) },
                onClose = { screen = Screen.Home() },
            )
        }
        // Its own owner, so that every visit starts with a new ViewModel.
        is Screen.Detail -> CompositionLocalProvider(
            LocalViewModelStoreOwner provides rememberViewModelStoreOwner(),
        ) {
            stateHolder.SaveableStateProvider("detail") {
                HabitDetailScreen(
                    habitId = current.habitId,
                    onEdit = { screen = Screen.Form(current.habitId) },
                    onRemoved = { removal ->
                        screen = when (removal) {
                            HabitRemoval.ARCHIVED -> Screen.Home(archivedHabitId = current.habitId)
                            HabitRemoval.DELETED -> Screen.Home()
                        }
                    },
                    onBack = { screen = Screen.Home() },
                )
            }
        }
        // Its own owner, for the same reason.
        is Screen.Form -> CompositionLocalProvider(
            LocalViewModelStoreOwner provides rememberViewModelStoreOwner(),
        ) {
            val isNew = current.habitId == NEW_HABIT_ID
            HabitFormScreen(
                habitId = current.habitId,
                template = current.template,
                onSaved = { screen = if (isNew) Screen.Home() else Screen.Detail(current.habitId) },
                onBack = {
                    screen = if (isNew) Screen.Templates else Screen.Detail(current.habitId)
                },
            )
        }
    }
}
