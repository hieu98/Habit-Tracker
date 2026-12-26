package com.hdt.habittracker

import com.hdt.habittracker.core.config.ConfigRepository
import com.hdt.habittracker.domain.BillingRepository
import org.koin.core.context.GlobalContext

/** The same as opening the app with `no_monetization`. Call it before the activity starts. */
suspend fun turnOffMonetization() =
    GlobalContext.get().get<ConfigRepository>().load(noMonetization = true)

/** For a test that needs an ad: a mock purchase made by hand on this phone is still stored, and Plus has no ads. */
suspend fun cancelPlus() = GlobalContext.get().get<BillingRepository>().cancel()
