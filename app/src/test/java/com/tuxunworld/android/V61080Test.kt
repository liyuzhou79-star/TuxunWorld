package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.108.0 mansion state cap. */
class V61080Test {
    @Test
    fun encodeKeepsLatest64() {
        val entries = LinkedHashMap<Long, Int>()
        for (i in 0 until 100) {
            entries[MansionState.key(i, -i)] = i
        }
        val back = MansionState.decode(
            MansionState.encode(entries)
        )
        assertEquals(64, back.size)
        assertEquals(99, back[MansionState.key(99, -99)])
        assertEquals(null, back[MansionState.key(0, 0)])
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
        assertTrue(gradle.contains("versionCode = 442"))
        assertTrue(gradle.contains("versionName = \"6.291.0\""))
    }
}
