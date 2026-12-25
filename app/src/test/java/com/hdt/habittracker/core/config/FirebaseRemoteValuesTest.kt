package com.hdt.habittracker.core.config

import android.app.Application
import com.google.firebase.FirebaseApp
import kotlin.time.Duration
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FirebaseRemoteValuesTest {

    /** What a build without google-services.json looks like. Also true for every unit test. */
    @Test
    fun `without Firebase there are no remote values and no error`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        assertEquals(emptyList<FirebaseApp>(), FirebaseApp.getApps(context))

        val remote = FirebaseRemoteValues(context, minFetchInterval = Duration.ZERO)
        remote.fetchAndActivate()

        assertEquals(emptyMap<String, String>(), remote.active())
    }
}
