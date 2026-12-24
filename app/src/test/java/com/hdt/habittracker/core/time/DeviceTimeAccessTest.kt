package com.hdt.habittracker.core.time

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceTimeAccessTest {

    // Gradle runs unit tests with the module directory as the working directory.
    private val sourceRoot = File("src/main/java/com/hdt/habittracker")

    // now(clock) is allowed: its time is injected.
    private val deviceTimeRead =
        Regex("""\bnow\(\s*\)|\bsystemDefault(Zone)?\(|\bClock\.system|\bcurrentTimeMillis\(""")

    @Test
    fun `only core time reads the device time and zone`() {
        val sources = sourceRoot.walk().filter { it.extension == "kt" }.toList()
        assertTrue("No sources found in ${sourceRoot.absolutePath}", sources.isNotEmpty())

        val offenders = sources
            .map { it.relativeTo(sourceRoot).invariantSeparatorsPath to it.readText() }
            .filter { (path, text) -> !path.startsWith("core/time/") && deviceTimeRead.containsMatchIn(text) }
            .map { (path, _) -> path }

        assertEquals(emptyList<String>(), offenders)
    }
}
