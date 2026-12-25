package com.hdt.habittracker

import com.hdt.habittracker.core.config.ConfigRepository
import org.koin.core.context.GlobalContext

/** The same as opening the app with `no_monetization`. Call it before the activity starts. */
suspend fun turnOffMonetization() =
    GlobalContext.get().get<ConfigRepository>().load(noMonetization = true)
