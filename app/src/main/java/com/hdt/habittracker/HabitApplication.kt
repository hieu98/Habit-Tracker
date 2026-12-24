package com.hdt.habittracker

import android.app.Application
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.di.viewModelModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class HabitApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@HabitApplication)
            modules(appModule, viewModelModule)
        }
    }
}
