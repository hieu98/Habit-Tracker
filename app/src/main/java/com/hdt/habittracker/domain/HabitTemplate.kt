package com.hdt.habittracker.domain

/** Declared in the order the app lists the goals. */
enum class Goal {
    HEALTH,
    FOCUS,
    SLEEP,
    CALM,
}

/** The habits the app suggests, in the order each goal lists them. Their names are in `core/ui`. */
enum class HabitTemplate(
    val goal: Goal,
    val emoji: String,
    val colorIndex: Int,
    val timeOfDay: TimeOfDay,
) {
    WATER(Goal.HEALTH, "💧", 0, TimeOfDay.MORNING),
    STRETCH(Goal.HEALTH, "🤸", 4, TimeOfDay.MORNING),
    WALK(Goal.HEALTH, "🚶", 2, TimeOfDay.AFTERNOON),
    PLAN_TASKS(Goal.FOCUS, "🎯", 5, TimeOfDay.MORNING),
    READ(Goal.FOCUS, "📖", 4, TimeOfDay.ANYTIME),
    PHONE_AWAY(Goal.FOCUS, "📵", 7, TimeOfDay.ANYTIME),
    NO_SCREENS(Goal.SLEEP, "😴", 0, TimeOfDay.EVENING),
    DIM_LIGHTS(Goal.SLEEP, "🌙", 7, TimeOfDay.EVENING),
    PLAN_TOMORROW(Goal.SLEEP, "📝", 1, TimeOfDay.EVENING),
    BREATHE(Goal.CALM, "🧘", 1, TimeOfDay.ANYTIME),
    GOOD_THING(Goal.CALM, "😊", 6, TimeOfDay.EVENING),
    STEP_OUTSIDE(Goal.CALM, "🌿", 3, TimeOfDay.ANYTIME),
}

val Goal.templates: List<HabitTemplate>
    get() = HabitTemplate.entries.filter { it.goal == this }
