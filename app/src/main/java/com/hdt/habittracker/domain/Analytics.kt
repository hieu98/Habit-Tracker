package com.hdt.habittracker.domain

import java.util.Currency

interface Analytics {

    fun log(event: AnalyticsEvent)

    fun set(property: UserProperty)
}

enum class ScreenName { SPLASH, ONBOARDING, HOME, SETTINGS, ARCHIVE, TEMPLATES, HABIT_DETAIL, HABIT_FORM }

enum class HabitSource { TEMPLATE, CUSTOM, ONBOARDING }

enum class CheckInFrom { HOME, ONBOARDING, NOTIFICATION }

enum class FreezeSource { VIDEO, PLUS }

enum class AdNetworkId { ADMOB, PANGLE, MINTEGRAL, UNITY }

enum class AdFormat { INTERSTITIAL, APP_OPEN, REWARDED, NATIVE }

enum class AdPlacement { APP_OPEN, FREEZE, NAV, RESUME, ONBOARDING, SPLASH_NATIVE }

enum class AdSkipReason { DISABLED, PLUS, CONSENT, CAP, OFFLINE, TIMEOUT, BACKGROUND, ERROR }

enum class PaywallTrigger { ONBOARDING, HABIT_LIMIT, FREEZE, SETTINGS }

enum class PurchaseFailReason { CANCELLED, ERROR }

/**
 * The events of section 6 in docs/SPEC-MONETIZATION.md. None of them takes a String or a [Habit],
 * so that no text of the user can end up in one. Values in [params] are Int, Long, Double, Boolean
 * or String.
 */
sealed class AnalyticsEvent(val name: String, vararg params: Pair<String, Any>) {

    val params: Map<String, Any> = mapOf(*params)

    data object OnboardingStart : AnalyticsEvent("onboarding_start")

    data class OnboardingGoal(val goal: Goal) : AnalyticsEvent("onboarding_goal", "goal" to goal.key)

    data class OnboardingDone(val habitCount: Int, val checkedIn: Boolean) :
        AnalyticsEvent("onboarding_done", "habit_count" to habitCount, "checked_in" to checkedIn)

    data class OnboardingSkip(val step: Int) : AnalyticsEvent("onboarding_skip", "step" to step)

    data class HabitCreated(val source: HabitSource, val hasReminder: Boolean, val activeCount: Int) :
        AnalyticsEvent(
            "habit_created",
            "source" to source.key,
            "has_reminder" to hasReminder,
            "active_count" to activeCount,
        )

    data class HabitArchived(val ageDays: Long) : AnalyticsEvent("habit_archived", "age_days" to ageDays)

    data class HabitDeleted(val ageDays: Long) : AnalyticsEvent("habit_deleted", "age_days" to ageDays)

    /** [streak] is the overall one, with this check-in. */
    data class CheckedIn(val from: CheckInFrom, val streak: Int, val isFirstToday: Boolean) :
        AnalyticsEvent(
            "check_in",
            "from" to from.key,
            "streak" to streak,
            "is_first_today" to isFirstToday,
        )

    data class AllDone(val habitCount: Int, val streak: Int) :
        AnalyticsEvent("all_done", "habit_count" to habitCount, "streak" to streak)

    /** [streak] is the one that was saved. */
    data class FreezeUsed(val days: Int, val streak: Int) :
        AnalyticsEvent("freeze_used", "days" to days, "streak" to streak)

    data class FreezeAdded(val source: FreezeSource) :
        AnalyticsEvent("freeze_added", "source" to source.key)

    data class StreakLost(val best: Int) : AnalyticsEvent("streak_lost", "best" to best)

    data object ReminderShown : AnalyticsEvent("reminder_shown")

    data object ReminderDone : AnalyticsEvent("reminder_done")

    data class AdShow(
        val placement: AdPlacement,
        val format: AdFormat,
        val network: AdNetworkId,
        val waitMs: Long,
    ) : AnalyticsEvent(
        "ad_show",
        "placement" to placement.key,
        "format" to format.key,
        "network" to network.key,
        "wait_ms" to waitMs,
    )

    data class AdSkip(val placement: AdPlacement, val reason: AdSkipReason) :
        AnalyticsEvent("ad_skip", "placement" to placement.key, "reason" to reason.key)

    data class AdRevenue(
        val placement: AdPlacement,
        val network: AdNetworkId,
        val value: Double,
        val currency: Currency,
    ) : AnalyticsEvent(
        "ad_revenue",
        "placement" to placement.key,
        "network" to network.key,
        "value" to value,
        "currency" to currency.currencyCode,
    )

    data class PaywallView(val trigger: PaywallTrigger, val plans: List<PlusPlan>) :
        AnalyticsEvent(
            "paywall_view",
            "trigger" to trigger.key,
            "plans" to plans.joinToString(",") { it.key },
        )

    data class PaywallClose(val trigger: PaywallTrigger, val seconds: Long) :
        AnalyticsEvent("paywall_close", "trigger" to trigger.key, "seconds" to seconds)

    data class PurchaseStart(val plan: PlusPlan, val hasTrial: Boolean, val trigger: PaywallTrigger) :
        AnalyticsEvent(
            "purchase_start",
            "plan" to plan.key,
            "has_trial" to hasTrial,
            "trigger" to trigger.key,
        )

    data class PurchaseFail(val plan: PlusPlan, val trigger: PaywallTrigger, val reason: PurchaseFailReason) :
        AnalyticsEvent(
            "purchase_fail",
            "plan" to plan.key,
            "trigger" to trigger.key,
            "reason" to reason.key,
        )

    data class PurchaseMock(
        val plan: PlusPlan,
        val hasTrial: Boolean,
        val trigger: PaywallTrigger,
        val value: Double,
        val currency: Currency,
    ) : AnalyticsEvent(
        "purchase_mock",
        "plan" to plan.key,
        "has_trial" to hasTrial,
        "trigger" to trigger.key,
        "value" to value,
        "currency" to currency.currencyCode,
    )

    data class HabitLimitHit(val limit: Int) : AnalyticsEvent("habit_limit_hit", "limit" to limit)

    data class ScreenView(val screen: ScreenName) :
        AnalyticsEvent("screen_view", "screen_name" to screen.key)
}

/** Takes no text of the user, for the same reason as [AnalyticsEvent]. */
sealed class UserProperty(val name: String, val value: String) {

    data class IsPlus(val isPlus: Boolean) : UserProperty("is_plus", isPlus.toString())

    data class CurrentGoal(val goal: Goal) : UserProperty("goal", goal.key)

    /** [count] is the number of active habits. */
    data class HabitCount(val count: Int) : UserProperty(
        "habit_count_bucket",
        when (count) {
            0 -> "0"
            1 -> "1"
            in 2..3 -> "2-3"
            in 4..5 -> "4-5"
            else -> "6+"
        },
    )
}

private val Enum<*>.key: String get() = name.lowercase()
