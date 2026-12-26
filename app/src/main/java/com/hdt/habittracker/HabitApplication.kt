package com.hdt.habittracker

import android.app.Application
import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.core.notification.createNewsChannel
import com.hdt.habittracker.core.notification.createReminderChannel
import com.hdt.habittracker.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class HabitApplication : Application() {
    /** Nothing else here: the ads SDKs and the database wait for the first frame of the splash. */
    override fun onCreate() {
        super.onCreate()
        val koin = startKoin {
            androidContext(this@HabitApplication)
            modules(appModule)
        }.koin
        createReminderChannel(this)
        createNewsChannel(this)
        koin.get<ConfigRepository>().startFetch(koin.get())
    }
}
