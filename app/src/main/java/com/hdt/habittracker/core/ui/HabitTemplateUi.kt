package com.hdt.habittracker.core.ui

import androidx.annotation.StringRes
import com.hdt.habittracker.R
import com.hdt.habittracker.domain.HabitTemplate

@get:StringRes
val HabitTemplate.label: Int
    get() = when (this) {
        HabitTemplate.WATER -> R.string.template_water
        HabitTemplate.STRETCH -> R.string.template_stretch
        HabitTemplate.WALK -> R.string.template_walk
        HabitTemplate.PLAN_TASKS -> R.string.template_plan_tasks
        HabitTemplate.READ -> R.string.template_read
        HabitTemplate.PHONE_AWAY -> R.string.template_phone_away
        HabitTemplate.NO_SCREENS -> R.string.template_no_screens
        HabitTemplate.DIM_LIGHTS -> R.string.template_dim_lights
        HabitTemplate.PLAN_TOMORROW -> R.string.template_plan_tomorrow
        HabitTemplate.BREATHE -> R.string.template_breathe
        HabitTemplate.GOOD_THING -> R.string.template_good_thing
        HabitTemplate.STEP_OUTSIDE -> R.string.template_step_outside
    }
