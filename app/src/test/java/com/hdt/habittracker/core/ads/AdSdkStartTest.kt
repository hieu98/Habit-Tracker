package com.hdt.habittracker.core.ads

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Looper
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** SPEC-MONETIZATION 1.1, 3.1 and 3.3.3: when and where the SDK of an ad network starts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AdSdkStartTest {

    private val app = RuntimeEnvironment.getApplication()

    @Test
    fun `no ad SDK is started by the manifest when the process opens`() {
        val startup = app.packageManager.getProviderInfo(
            ComponentName(app, "androidx.startup.InitializationProvider"),
            PackageManager.GET_META_DATA,
        )
        val adPackages = listOf("com.unity3d.", "com.mbridge.", "com.bytedance.")

        val started = startup.metaData.keySet().filter { name -> adPackages.any(name::startsWith) }

        assertEquals(emptyList<String>(), started)
    }

    @Test
    fun `Mintegral starts its SDK off the main thread`() {
        val context = ThreadRecordingContext(app)
        val scope = CoroutineScope(Dispatchers.Default)
        // The SDK may fail or never answer here. Only the thread that hands it the context counts.
        scope.launch { runCatching { MintegralNetwork(context, scope).initialize() } }

        val deadline = System.nanoTime() + 10_000_000_000
        while (context.firstUse.get() == null && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        scope.cancel()

        val thread = context.firstUse.get()
        assertNotNull("the SDK was never given the context", thread)
        assertEquals("started on the main thread", false, thread == Looper.getMainLooper().thread)
    }
}

/** Remembers the thread that used the context first. */
private class ThreadRecordingContext(base: Context) : ContextWrapper(base) {

    val firstUse = AtomicReference<Thread>()

    private fun used() {
        firstUse.compareAndSet(null, Thread.currentThread())
    }

    override fun getApplicationContext(): Context = this.also { used() }
    override fun getPackageName(): String = super.getPackageName().also { used() }
    override fun getPackageManager(): PackageManager = super.getPackageManager().also { used() }
    override fun getApplicationInfo(): ApplicationInfo = super.getApplicationInfo().also { used() }
    override fun getResources(): Resources = super.getResources().also { used() }
    override fun getSystemService(name: String): Any? = super.getSystemService(name).also { used() }
    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences =
        super.getSharedPreferences(name, mode).also { used() }
}
