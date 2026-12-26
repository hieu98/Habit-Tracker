package com.hdt.habittracker.feature.paywall

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.core.ads.InMemoryPreferences
import com.hdt.habittracker.core.ads.noAds
import com.hdt.habittracker.core.config.RemoteValues
import com.hdt.habittracker.data.FakeClock
import com.hdt.habittracker.data.MockBillingRepository
import com.hdt.habittracker.di.appModule
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.BillingRepository
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.FakeAnalytics
import com.hdt.habittracker.domain.FakeCheckInRepository
import com.hdt.habittracker.domain.FakeHabitRepository
import com.hdt.habittracker.domain.FakeHomeNoticeRepository
import com.hdt.habittracker.domain.FakeOnboardingRepository
import com.hdt.habittracker.domain.FakeSettingsRepository
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.HomeNoticeRepository
import com.hdt.habittracker.domain.MockCheckout
import com.hdt.habittracker.domain.OnboardingRepository
import com.hdt.habittracker.domain.PaywallTrigger
import com.hdt.habittracker.domain.ProductOffer
import com.hdt.habittracker.domain.ProductsResult
import com.hdt.habittracker.domain.PurchaseFailReason
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.domain.TimeOfDay
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Screen 22 in the real activity, with a free limit of 1 habit that is already reached. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp")
class PaywallFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val clock = FakeClock(Instant.parse("2027-01-20T17:00:00Z"), ZoneId.of("America/New_York"))
    private val analytics = FakeAnalytics()
    private val habits = FakeHabitRepository().apply { stored.value = listOf(habit(1, "Read")) }
    private val store =
        MockBillingRepository(InMemoryPreferences(), clock, CoroutineScope(Dispatchers.Unconfined))

    /** The store gives no prices while this is true. */
    private var hasNoPrices = false
    private val billing = object : BillingRepository by store {
        override suspend fun connect(products: List<ProductOffer>) = store.connect(products)

        override suspend fun products() =
            if (hasNoPrices) ProductsResult.Unavailable else store.products()
    }

    private var scenario: ActivityScenario<MainActivity>? = null

    private fun start(vararg remoteValues: Pair<String, String>) {
        val values = mapOf("free_habit_limit" to "1", *remoteValues)
        startKoin {
            androidContext(RuntimeEnvironment.getApplication())
            val fakes = module {
                single<Clock> { clock }
                single<Analytics> { analytics }
                single<HabitRepository> { habits }
                single<CheckInRepository> { FakeCheckInRepository(clock) }
                single<OnboardingRepository> { FakeOnboardingRepository() }
                single<HomeNoticeRepository> { FakeHomeNoticeRepository() }
                single<SettingsRepository> { FakeSettingsRepository() }
                single<BillingRepository> { billing }
                single<MockCheckout> { store }
                single<RemoteValues> {
                    object : RemoteValues {
                        override suspend fun fetchAndActivate() = Unit
                        override suspend fun active() = values
                    }
                }
            }
            modules(appModule, noAds, fakes)
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
    }

    @After
    fun stop() {
        scenario?.close()
        stopKoin()
    }

    @Test
    fun `at the limit saving opens the paywall, closing keeps the form and buying saves`() {
        start()
        writeHabit("Walk")

        compose.onNodeWithText("Room for more habits").assertIsDisplayed()
        compose.onNodeWithText("You're using your 1 free habit.").assertExists()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Walk").assertExists()
        assertEquals(1, habits.stored.value.size)

        tap("Save habit")
        tap("Try 7 days free")
        tap("Buy")

        compose.onNodeWithText("2 habits", substring = true).assertDoesNotExist()
        compose.onNodeWithText("0 of 2 done").assertExists()
        assertEquals(2, analytics.named("habit_limit_hit").size)
        assertEquals(1, analytics.named("purchase_mock").size)
        assertEquals(2, analytics.named("paywall_view").size)
        assertEquals(1, analytics.named("paywall_close").size)
    }

    @Test
    fun `restoring at the limit waits for the purchase`() {
        habits.stored.value += habit(2, "Walk").copy(archivedAt = clock.now)
        start()
        compose.onNodeWithContentDescription("Settings").performClick()
        tap("Archived habits")

        tap("Restore")
        compose.onNodeWithText("Room for more habits").assertExists()
        assertEquals(clock.now, habits.stored.value[1].archivedAt)

        tap("Try 7 days free")
        tap("Buy")
        assertEquals(null, habits.stored.value[1].archivedAt)
        compose.onNodeWithText("Nothing archived").assertExists()
    }

    @Test
    fun `the freeze sheet and Settings open it and get the user back`() {
        start()
        tap("1 freeze")
        tap("Skip the videos with Plus")

        compose.onNodeWithText("Skip the videos").assertExists()
        back()
        compose.onNodeWithText("Freezes save your streak").assertExists()
        scenario!!.onActivity { ShadowDialog.getLatestDialog().onBackPressed() }
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Settings").performClick()
        tap("Get Plus")
        compose.onNodeWithText("Keep every streak").assertExists()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Privacy policy").assertExists()
        assertEquals(
            listOf(PaywallTrigger.FREEZE, PaywallTrigger.SETTINGS),
            analytics.events.filterIsInstance<AnalyticsEvent.PaywallView>().map { it.trigger },
        )
    }

    @Test
    fun `a failed and a cancelled purchase, then Settings shows what was bought`() {
        start()
        compose.onNodeWithContentDescription("Settings").performClick()
        tap("Get Plus")

        tap("Restore purchase")
        compose.onNodeWithText("No purchase to restore").assertExists()
        tap("Try 7 days free")
        compose.onNodeWithText("Try 7 days free").performClick()
        tap("Cancel")
        tap("Try 7 days free")
        tap("Simulate an error")
        assertEquals(
            listOf(PurchaseFailReason.CANCELLED, PurchaseFailReason.ERROR),
            analytics.events.filterIsInstance<AnalyticsEvent.PurchaseFail>().map { it.reason },
        )
        assertEquals(2, analytics.named("purchase_start").size)

        tap("Try 7 days free")
        tap("Buy")
        tap("You have Plus")
        compose.onNodeWithText("Yearly plan, $29.99 per year").assertExists()
        compose.onNodeWithText("Started Jan 20, 2027").assertExists()
        compose.onNodeWithText("Free until Jan 27, 2027").assertExists()
        tap("Cancel test subscription")
        compose.onNodeWithText("Get Plus").assertExists()
    }

    /** A tap on a reminder clears the task: a new activity without saved state, in the same process. */
    @Test
    fun `a new start of the app drops the open purchase dialog`() {
        start()
        compose.onNodeWithContentDescription("Settings").performClick()
        tap("Get Plus")
        tap("Try 7 days free")
        compose.onNodeWithText("Test purchase").assertExists()

        scenario!!.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()

        compose.onNodeWithText("Test purchase").assertDoesNotExist()
        compose.onNodeWithText("0 of 1 done").assertExists()
        assertEquals(0, analytics.named("purchase_mock").size)
    }

    @Test
    fun `without prices there is Try again and nothing to buy`() {
        hasNoPrices = true
        start()
        compose.onNodeWithContentDescription("Settings").performClick()
        tap("Get Plus")

        compose.onNodeWithText("Prices aren't available right now").assertExists()
        compose.onNodeWithText("Continue").assertIsNotEnabled()

        hasNoPrices = false
        tap("Try again")
        compose.onNodeWithText("Try 7 days free").assertIsDisplayed()
        compose.onNodeWithText("Save 49%").assertExists()
        compose.onNodeWithText("$2.50/month").assertExists()
    }

    @Test
    fun `with the paywall off there is no way in and no limit`() {
        start("paywall_enabled" to "false")
        tap("1 freeze")
        compose.onNodeWithText("Skip the videos with Plus").assertDoesNotExist()
        scenario!!.onActivity { ShadowDialog.getLatestDialog().onBackPressed() }
        compose.waitForIdle()

        writeHabit("Walk")
        compose.onNodeWithText("0 of 2 done").assertExists()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Get Plus").assertDoesNotExist()
    }

    @Test
    fun `the price terms are on the screen at a large font`() {
        RuntimeEnvironment.setFontScale(1.3f)
        start()
        compose.onNodeWithContentDescription("Settings").performClick()
        tap("Get Plus")

        compose.onNodeWithText("Try 7 days free").assertIsDisplayed()
        compose.onNodeWithText(
            "Free for 7 days, then $29.99 per year. Renews automatically. Cancel anytime.",
        ).assertIsDisplayed()
        // Also for looking at: build/renders in the app module.
        scenario!!.onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val file = File("build/renders/paywall.png").apply { parentFile?.mkdirs() }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun writeHabit(name: String) {
        compose.onNodeWithContentDescription("Add a habit").performClick()
        tap("Write your own")
        compose.onNode(hasSetTextAction()).performTextInput(name)
        tap("Save habit")
    }

    private fun tap(text: String) {
        val node = compose.onNodeWithText(text)
        // Not everything is inside a part that scrolls.
        runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    private fun back() {
        scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun habit(id: Long, name: String) = Habit(
        id = id,
        name = name,
        emoji = "📖",
        colorIndex = 4,
        timeOfDay = TimeOfDay.MORNING,
        sortOrder = id.toInt(),
        createdDate = LocalDate.of(2027, 1, 10),
    )
}
