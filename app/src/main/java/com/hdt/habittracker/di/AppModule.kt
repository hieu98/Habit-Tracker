package com.hdt.habittracker.di

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.hdt.habittracker.BuildConfig
import com.hdt.habittracker.core.ads.AdConsent
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.ads.ConsentSdk
import com.hdt.habittracker.core.ads.UmpConsentSdk
import com.hdt.habittracker.core.network.InternetGate
import com.hdt.habittracker.core.ads.AdMobNetwork
import com.hdt.habittracker.core.ads.MintegralNetwork
import com.hdt.habittracker.core.ads.PangleNetwork
import com.hdt.habittracker.core.ads.UnityNetwork
import com.hdt.habittracker.core.analytics.FirebaseOrLogcatAnalytics
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.config.FirebaseRemoteValues
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.core.network.DeviceNetworkStatus
import com.hdt.habittracker.core.network.NetworkStatus
import com.hdt.habittracker.core.notification.Reminders
import com.hdt.habittracker.core.paywall.Paywall
import com.hdt.habittracker.domain.HabitLimit
import com.hdt.habittracker.feature.paywall.PaywallViewModel
import com.hdt.habittracker.feature.settings.PlusViewModel
import com.hdt.habittracker.core.time.DeviceClock
import com.hdt.habittracker.core.time.TodayTicker
import com.hdt.habittracker.data.DataStoreHomeNoticeRepository
import com.hdt.habittracker.data.DataStoreOnboardingRepository
import com.hdt.habittracker.data.DataStoreSettingsRepository
import com.hdt.habittracker.data.HabitDatabase
import com.hdt.habittracker.data.MockBillingRepository
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.MockCheckout
import com.hdt.habittracker.data.RoomCheckInRepository
import com.hdt.habittracker.data.RoomHabitRepository
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.CheckInUseCase
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.HabitSource
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.ObserveHabitDetailUseCase
import com.hdt.habittracker.domain.ObserveHomeUseCase
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.feature.archive.ArchivedHabitsViewModel
import com.hdt.habittracker.feature.habitdetail.HabitDetailViewModel
import com.hdt.habittracker.feature.habitform.HabitForm
import com.hdt.habittracker.feature.habitform.HabitFormViewModel
import com.hdt.habittracker.feature.home.HomeViewModel
import com.hdt.habittracker.feature.onboarding.OnboardingViewModel
import com.hdt.habittracker.feature.settings.SettingsViewModel
import com.hdt.habittracker.feature.splash.SplashViewModel
import java.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.hdt.habittracker.feature.home.FreezeViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    single<Clock> { DeviceClock() }
    // For waiting times: the user can not change it, unlike the clock.
    single<TimeSource> { TimeSource.Monotonic }
    // For work that has to outlive a screen.
    single { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single<NetworkStatus> { DeviceNetworkStatus(androidContext()) }
    single { TodayTicker(androidContext(), get()) }
    single {
        Room.databaseBuilder(androidContext(), HabitDatabase::class.java, "habits.db")
            .addMigrations(HabitDatabase.MIGRATION_1_2)
            .build()
    }
    single { get<HabitDatabase>().habitDao() }
    single { get<HabitDatabase>().checkInDao() }
    single<HabitRepository> { RoomHabitRepository(get(), get()) }
    single<CheckInRepository> { RoomCheckInRepository(get(), get()) }
    single<DataStore<Preferences>> {
        PreferenceDataStoreFactory.create(
            // Without it one damaged file would crash every start of the app.
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        ) { androidContext().preferencesDataStoreFile("settings") }
    }
    single<OnboardingRepository> { DataStoreOnboardingRepository(get()) }
    single<HomeNoticeRepository> { DataStoreHomeNoticeRepository(get()) }
    single<SettingsRepository> { DataStoreSettingsRepository(get()) }
    single { MockBillingRepository(get(), get(), get()) }
    single<BillingRepository> { get<MockBillingRepository>() }
    single<MockCheckout> { get<MockBillingRepository>() }
    single<Analytics> { FirebaseOrLogcatAnalytics(androidContext()) }
    single { Reminders(androidContext(), get(), get(), get(), get(), get(), get()) }
    single { CheckInUseCase(get(), get(), get(), get()) }
    factory { ObserveHomeUseCase(get(), get(), get()) }
    factory { ObserveHabitDetailUseCase(get(), get(), get()) }
    single<RemoteValues> {
        FirebaseRemoteValues(androidContext(), minFetchInterval = if (BuildConfig.DEBUG) 0.hours else 1.hours)
    }
    single { ConfigRepository(get(), get(), isDebug = BuildConfig.DEBUG) }
    single {
        AdManager(
            networks = listOf(
                AdMobNetwork(androidContext()),
                PangleNetwork(androidContext(), get()),
                MintegralNetwork(androidContext(), get()),
                UnityNetwork(androidContext(), get()),
            ),
            dataStore = get(),
            analytics = get(),
            clock = get(),
            scope = get(),
            billing = get(),
            wasAllowed = { get<AdConsent>().wasAllowed() },
        )
    }
    viewModel { (noMonetization: Boolean?, isNewStart: Boolean) ->
        SplashViewModel(noMonetization, isNewStart, get(), get(), get(), get(), get(), get(), get(), get())
    }
    single<ConsentSdk> { UmpConsentSdk(androidContext()) }
    single { AdConsent(get(), get()) }
    single { InternetGate(get(), get(), get(), get()) }
    viewModel { OnboardingViewModel(get(), get(), get(), get(), get(), get(), get()) }
    single { Paywall(get(), get(), get(), get()) }
    single<HabitLimit> { get<Paywall>() }
    viewModel { PaywallViewModel(get(), get(), get(), get(), get()) }
    viewModel { PlusViewModel(get(), get(), get(), get(), get()) }
    viewModel {
        HomeViewModel(get(), get(), get(), get(), get(), get(), get(), get<AdManager>().isAdOpen, get())
    }
    viewModel { FreezeViewModel(get(), get(), get(), get(), get(), get(), get()) }
    viewModel { (habitId: Long) -> HabitDetailViewModel(habitId, get(), get(), get(), get()) }
    viewModel { SettingsViewModel(get()) }
    viewModel { ArchivedHabitsViewModel(get(), get()) }
    viewModel { (habitId: Long, newForm: HabitForm, source: HabitSource) ->
        HabitFormViewModel(habitId, get(), get(), get(), get(), get(), newForm, source, get())
    }
}
