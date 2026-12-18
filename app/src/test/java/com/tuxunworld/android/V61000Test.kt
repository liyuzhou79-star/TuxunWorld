package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.100.0 far cell key. */
class V61000Test {
    @Test
    fun farCellsUnique() {
        val a = ChunkPipeline.cellKey(9999999, 64, -9999999)
        assertNotEquals(a, ChunkPipeline.cellKey(9999999 - 4194304, 64, -9999999))
        assertNotEquals(a, ChunkPipeline.cellKey(9999999, 64, -9999999 + 2097152))
        assertNotEquals(a, ChunkPipeline.cellKey(9999999, 65, -9999999))
        assertEquals(a, ChunkPipeline.cellKey(9999999, 64, -9999999))
        assertNotEquals(
            ChunkPipeline.cellKey(-1, 0, 0),
            ChunkPipeline.cellKey(0, 0, -1)
        )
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
        assertTrue(gradle.contains("versionCode = 486"))
        assertTrue(gradle.contains("versionName = \"6.335.0\""))
    }
}
