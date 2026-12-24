package com.hdt.habittracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HabitNameTest {

    @Test
    fun `accepts 1 to 40 characters`() {
        assertNull(habitNameError("R"))
        assertNull(habitNameError("a".repeat(40)))
    }

    @Test
    fun `rejects an empty name or one made of spaces only`() {
        assertEquals(HabitNameError.EMPTY, habitNameError(""))
        assertEquals(HabitNameError.EMPTY, habitNameError(" \t\n "))
    }

    @Test
    fun `rejects 41 characters`() {
        assertEquals(HabitNameError.TOO_LONG, habitNameError("a".repeat(41)))
    }

    @Test
    fun `spaces around the name do not count but spaces inside do`() {
        assertNull(habitNameError("  " + "a".repeat(40) + "  "))
        assertEquals(5, habitNameLength("  a b c "))
    }

    @Test
    fun `an emoji counts as one character`() {
        assertEquals(1, habitNameLength("💧"))
        assertNull(habitNameError("💧".repeat(40)))
        assertEquals(HabitNameError.TOO_LONG, habitNameError("💧".repeat(41)))
    }
}
