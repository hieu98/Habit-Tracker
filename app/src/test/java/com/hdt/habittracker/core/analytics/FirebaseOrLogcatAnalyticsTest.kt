package com.hdt.habittracker.core.analytics

import android.app.Application
import com.google.firebase.FirebaseApp
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.CheckInFrom
import com.hdt.habittracker.domain.UserProperty
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FirebaseOrLogcatAnalyticsTest {

    private val checkIn = AnalyticsEvent.CheckedIn(CheckInFrom.HOME, streak = 3, isFirstToday = true)

    @Test
    fun `without Firebase events go to Logcat`() {
        val context = RuntimeEnvironment.getApplication()
        assertEquals(emptyList<FirebaseApp>(), FirebaseApp.getApps(context))

        val analytics = FirebaseOrLogcatAnalytics(context)
        analytics.log(checkIn)
        analytics.set(UserProperty.HabitCount(2))

        assertEquals(
            listOf(
                "check_in {from=home, streak=3, is_first_today=true}",
                "user property habit_count_bucket=2-3",
            ),
            ShadowLog.getLogsForTag("Analytics").map { it.msg },
        )
    }

    @Test
    fun `parameters have types that Firebase accepts`() {
        val bundle = checkIn.params.toBundle()

        assertEquals("home", bundle.getString("from"))
        assertEquals(3L, bundle.getLong("streak"))
        assertEquals(1L, bundle.getLong("is_first_today"))
    }
}
