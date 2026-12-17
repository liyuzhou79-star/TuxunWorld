package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.68.0 Topsoil seed drops. */
class V6680Test {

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
    fun seedDrops() {
        assertEquals(
            Items.WHEAT_SEEDS,
            Farming.seedDropFor(Blocks.RAIN_GRASS, 0.34f)
        )
        assertNull(Farming.seedDropFor(Blocks.RAIN_GRASS, 0.35f))
        assertEquals(
            Items.BERRY_SEEDS,
            Farming.seedDropFor(Blocks.MYCELIUM, 0.34f)
        )
        assertNull(Farming.seedDropFor(Blocks.MYCELIUM, 0.35f))
        assertEquals(
            Items.WHEAT_SEEDS,
            Farming.seedDropFor(Blocks.GRASS, 0.1f)
        )
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 418"))
        assertTrue(gradle.contains("versionName = \"6.267.0\""))
    }
}
