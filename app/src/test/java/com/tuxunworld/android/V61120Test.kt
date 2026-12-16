package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.112.0 save list summary parse. */
class V61120Test {
    @Test
    fun summaryMatchesFullForListFields() {
        val meta = SaveMeta()
        meta.name = "长玩世界"
        meta.seed = 424242L
        meta.updatedAt = 123456789L
        meta.generatorVersion = 37
        meta.exaggerated = true
        meta.exaggeratedLevel = 1.5f
        meta.undergroundDepth = 256
        meta.chests = "x".repeat(100000)
        meta.explored = "y".repeat(100000)
        val text = SaveStore.encodeMeta(meta)
        val full = SaveStore.decodeMeta(text)
        val sum = SaveStore.decodeMetaSummary(text)
        assertEquals(full.name, sum.name)
        assertEquals(full.seed, sum.seed)
        assertEquals(full.updatedAt, sum.updatedAt)
        assertEquals(full.generatorVersion, sum.generatorVersion)
        assertEquals(full.exaggerated, sum.exaggerated)
        assertEquals(full.exaggeratedLevel, sum.exaggeratedLevel)
        assertEquals(full.undergroundDepth, sum.undergroundDepth)
        assertEquals(full.earthTemplate, sum.earthTemplate)
        assertEquals(full.earthScale, sum.earthScale)
        assertEquals("", sum.chests)
        assertEquals("", sum.explored)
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
        assertTrue(gradle.contains("versionCode = 314"))
        assertTrue(gradle.contains("versionName = \"6.163.0\""))
    }
}
