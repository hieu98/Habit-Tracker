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
    /** About how long it takes, to show how small the habit is. */
    val minutes: Int,
) {
    WATER(Goal.HEALTH, "💧", 0, TimeOfDay.MORNING, 1),
    STRETCH(Goal.HEALTH, "🤸", 4, TimeOfDay.MORNING, 2),
    WALK(Goal.HEALTH, "🚶", 2, TimeOfDay.AFTERNOON, 10),
    PLAN_TASKS(Goal.FOCUS, "🎯", 5, TimeOfDay.MORNING, 2),
    READ(Goal.FOCUS, "📖", 4, TimeOfDay.ANYTIME, 3),
    PHONE_AWAY(Goal.FOCUS, "📵", 7, TimeOfDay.ANYTIME, 10),
    NO_SCREENS(Goal.SLEEP, "😴", 0, TimeOfDay.EVENING, 30),
    DIM_LIGHTS(Goal.SLEEP, "🌙", 7, TimeOfDay.EVENING, 1),
    PLAN_TOMORROW(Goal.SLEEP, "📝", 1, TimeOfDay.EVENING, 2),
    BREATHE(Goal.CALM, "🧘", 1, TimeOfDay.ANYTIME, 1),
    GOOD_THING(Goal.CALM, "😊", 6, TimeOfDay.EVENING, 1),
    STEP_OUTSIDE(Goal.CALM, "🌿", 3, TimeOfDay.ANYTIME, 5),
}

val Goal.templates: List<HabitTemplate>
    get() = HabitTemplate.entries.filter { it.goal == this }
