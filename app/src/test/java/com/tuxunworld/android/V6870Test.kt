package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.87.0 frame-time metrics + turn prefetch. */
class V6870Test {
    @Test
    fun turnPrefetchTiers() {
        assertEquals(0, ChunkPipeline.turnPrefetchExtra(0.2f))
        assertEquals(3, ChunkPipeline.turnPrefetchExtra(1.2f))
        assertEquals(6, ChunkPipeline.turnPrefetchExtra(-2.5f))
        assertEquals(10, ChunkPipeline.turnPrefetchExtra(4f))
    }

    @Test
    fun percentilesOneSort() {
        val stats = FrameStats()
        for (i in 1..100) stats.recordFrame(i.toFloat())
        val pct = stats.percentiles()
        assertEquals(50f, pct[0], 0.01f)
        assertEquals(95f, pct[1], 0.01f)
        assertEquals(99f, pct[2], 0.01f)
        assertTrue(stats.perfLine(1, 1, 0, 0, 0, 0, 0, 1, 2)
            .contains("p50="))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = listOf(
            File("app/build.gradle.kts"),
            File("../app/build.gradle.kts"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" +
                    "app/build.gradle.kts"
            )
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 255"))
        assertTrue(gradle.contains("versionName = \"6.104.0\""))
    }
}
