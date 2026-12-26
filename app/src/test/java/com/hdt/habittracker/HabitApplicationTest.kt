package com.hdt.habittracker

import android.app.NotificationManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/** SPEC-MONETIZATION 1.1 step 1: a process that opens no splash starts no ads. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HabitApplication::class)
class HabitApplicationTest {

    @After
    fun tearDown() = stopKoin()

    @Test
    fun `creating the application starts no ads SDK and loads no ad`() {
        // Robolectric may create the application only on this call, so it has to come first.
        val app = RuntimeEnvironment.getApplication()
        // Anything wrongly started runs in the background.
        Thread.sleep(500)

        // Every start of an SDK and every load is logged under this tag in debug builds.
        assertEquals(emptyList<String>(), ShadowLog.getLogsForTag("Ads").map { it.msg })
        val manager = app.getSystemService(NotificationManager::class.java)
        // Both exist from the first start: SPEC-MONETIZATION 10 sends its news to a channel of its own.
        assertEquals(setOf("reminders", "news"), manager.notificationChannels.map { it.id }.toSet())
    }
}
