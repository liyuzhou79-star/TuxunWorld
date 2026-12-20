package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.60.0 Villager dialogue expansion. */
class V6600Test {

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
    fun newLinesRotateIn() {
        // Daytime: 0.25 of the cycle is morning.
        val farmer = (0 until 8).map {
            Villagers.lineFor(Villagers.FARMER, 0.25f, it)
        }
        assertTrue(farmer.any { it.contains("曜钻矿石") })
        val fisher = (0 until 8).map {
            Villagers.lineFor(Villagers.FISHER, 0.25f, it)
        }
        assertTrue(fisher.any { it.contains("钓起金块") })
        assertEquals8(farmer)
        assertEquals8(fisher)
    }

    private fun assertEquals8(lines: List<String>) {
        assertTrue(lines.toSet().size == 8)
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 638"))
        assertTrue(gradle.contains("versionName = \"6.487.0\""))
    }
}
