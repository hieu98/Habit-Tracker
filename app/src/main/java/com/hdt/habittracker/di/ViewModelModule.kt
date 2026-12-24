package com.hdt.habittracker.di

import com.hdt.habittracker.ui.edithabit.EditHabitViewModel
import com.hdt.habittracker.ui.home.HomeViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val viewModelModule = module {
    viewModelOf(::HomeViewModel)
    viewModelOf(::EditHabitViewModel)
}
