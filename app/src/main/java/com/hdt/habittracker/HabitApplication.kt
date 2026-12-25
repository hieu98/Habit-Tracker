package com.hdt.habittracker

import android.app.Application
import com.hdt.habittracker.core.ads.AdLog
import com.hdt.habittracker.core.ads.AdManager
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.di.appModule
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class HabitApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val koin = startKoin {
            androidContext(this@HabitApplication)
            modules(appModule)
        }.koin
        startConfigAndAds(koin.get(), koin.get(), koin.get())
    }
}

/**
 * The slow steps before the first ad, at the same time and in the background. The SDKs go by the
 * config of the last start of the app, because the new one comes too late for them.
 */
internal fun startConfigAndAds(scope: CoroutineScope, config: ConfigRepository, ads: AdManager) {
    config.startFetch(scope)
    // Without the stored config the splash starts the SDKs.
    val onError = CoroutineExceptionHandler { _, e -> AdLog.step("no stored config: $e") }
    scope.launch(onError) { ads.initialize(config.stored()) }
}
