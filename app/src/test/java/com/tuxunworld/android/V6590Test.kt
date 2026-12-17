package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.59.0 New-ore experience. */
class V6590Test {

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
    fun newOreXp() {
        assertEquals(4, Experience.xpForBlock(Blocks.COPPER_ORE))
        assertEquals(9, Experience.xpForBlock(Blocks.AZURE_ORE))
        assertEquals(
            11, Experience.xpForBlock(Blocks.STARLIGHT_ORE)
        )
        assertEquals(13, Experience.xpForBlock(Blocks.JADE_ORE))
        assertEquals(
            16, Experience.xpForBlock(Blocks.YAO_DIAMOND_ORE)
        )
        assertEquals(3, Experience.xpForBlock(Blocks.COAL))
        assertEquals(0, Experience.xpForBlock(Blocks.STONE))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 417"))
        assertTrue(gradle.contains("versionName = \"6.266.0\""))
    }
}
