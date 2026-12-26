package com.hdt.habittracker.core.ads

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import com.google.android.ump.ConsentForm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UmpFormTest {

    @Test
    fun `a form that goes with its activity is seen as lost`() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        // An SDK that never says that the form is gone.
        val form = ConsentForm { _, _ -> }
        var wasDestroyed: Boolean? = null
        // The dispatcher of viewModelScope.
        CoroutineScope(Dispatchers.Main.immediate).launch {
            form.showAndWait(controller.get())
            wasDestroyed = controller.get().isDestroyed
        }
        assertEquals(null, wasDestroyed)

        controller.destroy()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(true, wasDestroyed)
    }
}
