package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.106.0 perf log line survives whole. */
class V61060Test {
    @Test
    fun lineCapHoldsPerfTail() {
        assertEquals(1024, DiagLog.MAX_LINE_CHARS)
        DiagLog.clear()
        val line = "perf " + "x".repeat(830) + " borderSkip=3"
        DiagLog.add(line)
        assertTrue(DiagLog.snapshot().contains("borderSkip=3"))
        DiagLog.clear()
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = listOf(
            File("app/build.gradle.kts"),
            File("../app/build.gradle.kts"),
            File(System.getProperty("user.home") +
                "/workspace/tuxunworld-project/repo/" +
                "app/build.gradle.kts")
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 312"))
        assertTrue(gradle.contains("versionName = \"6.161.0\""))
    }
}
