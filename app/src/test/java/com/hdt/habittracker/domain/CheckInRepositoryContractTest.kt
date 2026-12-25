package com.hdt.habittracker.domain

import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Test

class CheckInRepositoryContractTest {

    // A default body would let an implementation that forgets freeze grants still compile.
    @Test
    fun `an implementation must provide both freeze grant functions itself`() {
        val withoutBody = CheckInRepository::class.java.declaredMethods
            .filter { Modifier.isAbstract(it.modifiers) }
            .map { it.name }
            .filter { it == "observeFreezeDates" || it == "addFreezeGrant" }
            .sorted()

        assertEquals(listOf("addFreezeGrant", "observeFreezeDates"), withoutBody)
    }
}
