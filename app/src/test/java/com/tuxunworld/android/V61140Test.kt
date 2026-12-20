package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.114.0 candidate-table cache cap. */
class V61140Test {
    @Test
    fun candidateCacheCapped() {
        assertEquals(24, ChunkPipeline.MAX_CANDIDATE_TABLES)
        // Table contents unchanged by the cap.
        assertEquals(3365, ChunkPipeline.streamCandidates(32).size)
        val src = listOf(
            File("app/src/main/java/com/tuxunworld/android/ChunkPipeline.kt"),
            File("../app/src/main/java/com/tuxunworld/android/ChunkPipeline.kt"),
            File(System.getProperty("user.home") +
                "/workspace/tuxunworld-project/repo/app/src/main/" +
                "java/com/tuxunworld/android/ChunkPipeline.kt")
        ).first { it.exists() }.readText()
        assertTrue(src.contains("MAX_CANDIDATE_TABLES"))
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
        assertTrue(gradle.contains("versionCode = 656"))
        assertTrue(gradle.contains("versionName = \"6.505.0\""))
    }
}
