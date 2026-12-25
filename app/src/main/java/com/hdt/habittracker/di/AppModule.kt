package com.hdt.habittracker.di

import androidx.room.Room
import com.hdt.habittracker.core.time.DeviceClock
import com.hdt.habittracker.core.time.TodayTicker
import com.hdt.habittracker.data.HabitDatabase
import com.hdt.habittracker.data.RoomCheckInRepository
import com.hdt.habittracker.data.RoomHabitRepository
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.ObserveHabitDetailUseCase
import com.hdt.habittracker.domain.ObserveHomeUseCase
import com.hdt.habittracker.feature.archive.ArchivedHabitsViewModel
import com.hdt.habittracker.feature.habitdetail.HabitDetailViewModel
import com.hdt.habittracker.feature.habitform.HabitForm
import com.hdt.habittracker.feature.habitform.HabitFormViewModel
import com.hdt.habittracker.feature.home.HomeViewModel
import java.time.Clock
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    single<Clock> { DeviceClock() }
    single { TodayTicker(androidContext(), get()) }
    single { Room.databaseBuilder(androidContext(), HabitDatabase::class.java, "habits.db").build() }
    single { get<HabitDatabase>().habitDao() }
    single { get<HabitDatabase>().checkInDao() }
    single<HabitRepository> { RoomHabitRepository(get(), get()) }
    single<CheckInRepository> { RoomCheckInRepository(get(), get()) }
    factory { ObserveHomeUseCase(get(), get(), get()) }
    factory { ObserveHabitDetailUseCase(get(), get(), get()) }
    viewModel { HomeViewModel(get(), get(), get(), get()) }
    viewModel { (habitId: Long) -> HabitDetailViewModel(habitId, get(), get(), get()) }
    viewModel { ArchivedHabitsViewModel(get()) }
    viewModel { (habitId: Long, newForm: HabitForm) ->
        HabitFormViewModel(habitId, get(), get(), get(), newForm)
    }
}
