package com.hdt.habittracker.core.config

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SPEC-MONETIZATION 3.12: `type_layout` and the default order of the native ad ids. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NativeLayoutConfigTest {

    private fun layouts(json: String): Pair<NativeLayout, NativeLayout> {
        val config = AppConfig.from(mapOf("ad_native_splash" to json, "ad_native_onboarding" to json))
        return config.adNativeSplash.layout to config.adNativeOnboarding.layout
    }

    @Test
    fun `a known value is used by both places`() {
        val left = NativeLayout.MEDIUM_MEDIA_LEFT
        val top = NativeLayout.MEDIUM_MEDIA_TOP

        assertEquals(left to left, layouts("""{"type_layout": "medium_media_left"}"""))
        assertEquals(top to top, layouts("""{"type_layout": "medium_media_top"}"""))
    }

    @Test
    fun `an unknown or missing value is the default of the place`() {
        val defaults = NativeLayout.MEDIUM_MEDIA_TOP to NativeLayout.MEDIUM_MEDIA_LEFT

        assertEquals(defaults, layouts("""{"type_layout": "big"}"""))
        assertEquals(defaults, layouts("""{"type_layout": 3}"""))
        assertEquals(defaults, layouts("{}"))
        assertEquals(defaults, layouts("not json"))
    }

    @Test
    fun `the image id comes before the video id by default`() {
        listOf(DefaultNativeSplashSlot, DefaultNativeOnboardingSlot).forEach { slot ->
            assertEquals(
                listOf("2247696110", "1044960115"),
                slot.steps.map { it.adUnit.substringAfter('/') },
            )
        }
    }
}
