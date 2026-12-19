package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.56.0 Main-world falling-leaf expansion. */
class V6560Test {

    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path), File("../$path"), File("repo/$path"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" + path
            )
        )
        return candidates.first { it.exists() }
    }

    @Test
    fun bigLeafAndBambooShed() {
        assertTrue(Plants.shedsLeaves(Blocks.BIG_LEAF))
        assertTrue(Plants.shedsLeaves(Blocks.BAMBOO))
        assertTrue(Plants.shedsLeaves(Blocks.LEAVES))
        assertFalse(Plants.shedsLeaves(Blocks.STONE))
        assertEquals(
            0xFF2E8A3E.toInt(),
            Plants.leafParticleColor(Blocks.BIG_LEAF)
        )
        assertEquals(
            0xFF6FA85C.toInt(),
            Plants.leafParticleColor(Blocks.BAMBOO)
        )
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 550"))
        assertTrue(gradle.contains("versionName = \"6.399.0\""))
    }
}
