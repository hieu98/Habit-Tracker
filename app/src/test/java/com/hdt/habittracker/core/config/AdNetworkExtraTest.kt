package com.hdt.habittracker.core.config

import android.app.Application
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.domain.AdNetworkId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SPEC-MONETIZATION section 7: the `ad_network` extra of debug builds. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AdNetworkExtraTest {

    private class Remote(private val values: Map<String, String>) : RemoteValues {
        override suspend fun fetchAndActivate() = Unit
        override suspend fun active() = values
    }

    private suspend fun load(
        network: String?,
        isDebug: Boolean = true,
        values: Map<String, String> = emptyMap(),
    ): AppConfig {
        val repository = ConfigRepository(Remote(values), InMemoryPreferences(), isDebug)
        repository.onlyNetwork = network
        repository.load(noMonetization = null)
        return repository.current()
    }

    @Test
    fun `each network can be picked`() = runTest {
        for (network in AdNetworkId.entries) {
            val config = load(network.name.lowercase())

            assertEquals(setOf(network), config.adSplash.steps.map { it.network }.toSet())
            assertEquals(setOf(network), config.adRewardFreeze.steps.map { it.network }.toSet())
        }
    }

    @Test
    fun `the default steps are used when the remote list lacks the network`() = runTest {
        val admobOnly = """{"list_ads": [{"network": "admob", "type": "inter", "ad_unit": "a"}]}"""

        val config = load("unity", values = mapOf("ad_splash" to admobOnly))

        assertEquals(listOf("video"), config.adSplash.steps.map { it.adUnit })
    }

    @Test
    fun `a release build and an unknown name change nothing`() = runTest {
        assertEquals(AppConfig(), load("unity", isDebug = false))
        assertEquals(AppConfig(), load("meta"))
        assertEquals(AppConfig(), load(null))
    }
}
