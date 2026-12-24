package com.hdt.habittracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitTemplateTest {

    @Test
    fun `every goal has its three templates in the order of the spec`() {
        val expected = mapOf(
            Goal.HEALTH to listOf(HabitTemplate.WATER, HabitTemplate.STRETCH, HabitTemplate.WALK),
            Goal.FOCUS to listOf(HabitTemplate.PLAN_TASKS, HabitTemplate.READ, HabitTemplate.PHONE_AWAY),
            Goal.SLEEP to listOf(HabitTemplate.NO_SCREENS, HabitTemplate.DIM_LIGHTS, HabitTemplate.PLAN_TOMORROW),
            Goal.CALM to listOf(HabitTemplate.BREATHE, HabitTemplate.GOOD_THING, HabitTemplate.STEP_OUTSIDE),
        )

        assertEquals(expected, Goal.entries.associateWith { it.templates })
        assertEquals(12, HabitTemplate.entries.size)
    }

    @Test
    fun `every template has one of the eight colors and an emoji`() {
        HabitTemplate.entries.forEach {
            assertTrue("$it", it.colorIndex in 0..7)
            assertTrue("$it", isSingleEmoji(it.emoji))
        }
    }
}
