package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.85.0 main-world map legend restored. */
class V6850Test {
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
    fun legendRowsSortedWithSea() {
        val rows = MapLegend.rows(
            mapOf(
                Survival.Biome.PLAINS to 30,
                Survival.Biome.DESERT to 10
            ),
            seaCount = 60
        )
        assertEquals(3, rows.size)
        assertEquals("海洋", rows[0].label)
        assertEquals(60f, rows[0].pct, 0.01f)
        assertTrue(rows[1].pct >= rows[2].pct)
    }

    @Test
    fun mainOnlyLegendWired() {
        val map = repoFile(
            "app/src/main/java/com/tuxunworld/android/MapView.kt"
        ).readText()
        assertTrue(map.contains("private var legendOpen = false"))
        assertTrue(map.contains("if (!w.isEarth && !w.isEarth1to1)")) // v6.505
        assertTrue(map.contains("drawLegend(canvas)"))
        assertFalse(map.contains("当前视口分布"))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 659"))
        assertTrue(gradle.contains("versionName = \"6.508.0\""))
    }
}
