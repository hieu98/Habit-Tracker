package com.hdt.habittracker.domain

import java.util.Currency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The names are what the reports are built on: section 6 of docs/SPEC-MONETIZATION.md. */
class AnalyticsTest {

    private val usd = Currency.getInstance("USD")

    @Test
    fun `events have the names and parameters of the spec`() {
        val expected = mapOf(
            AnalyticsEvent.OnboardingStart to "onboarding_start {}",
            AnalyticsEvent.OnboardingGoal(Goal.SLEEP) to "onboarding_goal {goal=sleep}",
            AnalyticsEvent.OnboardingDone(habitCount = 2, checkedIn = true) to
                "onboarding_done {habit_count=2, checked_in=true}",
            AnalyticsEvent.OnboardingSkip(step = 1) to "onboarding_skip {step=1}",
            AnalyticsEvent.HabitCreated(HabitSource.TEMPLATE, hasReminder = false, activeCount = 3) to
                "habit_created {source=template, has_reminder=false, active_count=3}",
            AnalyticsEvent.HabitArchived(ageDays = 4) to "habit_archived {age_days=4}",
            AnalyticsEvent.HabitDeleted(ageDays = 5) to "habit_deleted {age_days=5}",
            AnalyticsEvent.CheckedIn(CheckInFrom.NOTIFICATION, streak = 6, isFirstToday = true) to
                "check_in {from=notification, streak=6, is_first_today=true}",
            AnalyticsEvent.AllDone(habitCount = 2, streak = 7) to "all_done {habit_count=2, streak=7}",
            AnalyticsEvent.FreezeUsed(days = 1, streak = 8) to "freeze_used {days=1, streak=8}",
            AnalyticsEvent.FreezeAdded(FreezeSource.VIDEO) to "freeze_added {source=video}",
            AnalyticsEvent.StreakLost(best = 9) to "streak_lost {best=9}",
            AnalyticsEvent.ReminderShown to "reminder_shown {}",
            AnalyticsEvent.ReminderDone to "reminder_done {}",
            AnalyticsEvent.AdShow(AdPlacement.APP_OPEN, AdFormat.INTERSTITIAL, AdNetworkId.ADMOB, 10) to
                "ad_show {placement=app_open, format=interstitial, network=admob, wait_ms=10}",
            AnalyticsEvent.AdSkip(AdPlacement.FREEZE, AdSkipReason.TIMEOUT) to
                "ad_skip {placement=freeze, reason=timeout}",
            AnalyticsEvent.AdRevenue(AdPlacement.FREEZE, AdNetworkId.PANGLE, 0.5, usd) to
                "ad_revenue {placement=freeze, network=pangle, value=0.5, currency=USD}",
            AnalyticsEvent.PaywallView(
                PaywallTrigger.HABIT_LIMIT,
                listOf(PlusPlan.YEARLY, PlusPlan.MONTHLY),
            ) to "paywall_view {trigger=habit_limit, plans=yearly,monthly}",
            AnalyticsEvent.PaywallClose(PaywallTrigger.SETTINGS, seconds = 3) to
                "paywall_close {trigger=settings, seconds=3}",
            AnalyticsEvent.PurchaseStart(PlusPlan.YEARLY, hasTrial = true, PaywallTrigger.FREEZE) to
                "purchase_start {plan=yearly, has_trial=true, trigger=freeze}",
            AnalyticsEvent.PurchaseFail(PlusPlan.WEEKLY, PaywallTrigger.ONBOARDING, PurchaseFailReason.ERROR) to
                "purchase_fail {plan=weekly, trigger=onboarding, reason=error}",
            AnalyticsEvent.PurchaseMock(PlusPlan.YEARLY, hasTrial = false, PaywallTrigger.SETTINGS, 29.99, usd) to
                "purchase_mock {plan=yearly, has_trial=false, trigger=settings, value=29.99, currency=USD}",
            AnalyticsEvent.HabitLimitHit(limit = 5) to "habit_limit_hit {limit=5}",
            AnalyticsEvent.ScreenView(ScreenName.HABIT_DETAIL) to
                "screen_view {screen_name=habit_detail}",
        )

        expected.forEach { (event, text) -> assertEquals(text, "${event.name} ${event.params}") }
        // No event of the spec is missing above, and none was added without being listed.
        assertEquals(eventClasses.toSet(), expected.keys.map { it.javaClass }.toSet())
    }

    /** What the user types is a String, so an event that cannot be given one cannot leak it. */
    @Test
    fun `no event and no user property can be given text`() {
        val propertyClasses = UserProperty::class.java.declaredClasses.toList()
        assertTrue(eventClasses.isNotEmpty() && propertyClasses.isNotEmpty())

        (eventClasses + propertyClasses).forEach { type ->
            type.declaredConstructors.flatMap { it.parameterTypes.toList() }.forEach { parameter ->
                assertFalse(
                    "${type.simpleName} takes ${parameter.simpleName}",
                    parameter.isAssignableFrom(String::class.java) ||
                        CharSequence::class.java.isAssignableFrom(parameter) ||
                        parameter in listOf(Habit::class.java, HabitDetail::class.java, Home::class.java),
                )
            }
        }
    }

    @Test
    fun `user properties have the names and values of the spec`() {
        assertEquals("goal" to "calm", UserProperty.CurrentGoal(Goal.CALM).pair)
        assertEquals("is_plus" to "true", UserProperty.IsPlus(true).pair)
        assertEquals("habit_count_bucket", UserProperty.HabitCount(0).name)
        assertEquals(
            listOf("0", "1", "2-3", "2-3", "4-5", "4-5", "6+", "6+"),
            (0..7).map { UserProperty.HabitCount(it).value },
        )
    }

    private val eventClasses: List<Class<*>> = AnalyticsEvent::class.java.declaredClasses.toList()

    private val UserProperty.pair get() = name to value
}
