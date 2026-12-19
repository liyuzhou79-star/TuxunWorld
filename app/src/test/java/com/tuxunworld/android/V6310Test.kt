package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.31.0 Iceland surface texture. */
class V6310Test {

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
    fun surfaceRules() {
        // Gentle grass stays grass, steep exposes rock.
        assertEquals(
            Blocks.GRASS,
            EarthTemplate.surfaceFor(3, 0, 10, 10)
        )
        assertEquals(
            Blocks.GRASS,
            EarthTemplate.surfaceFor(2, 5, 10, 10)
        )
        assertEquals(
            Blocks.STONE,
            EarthTemplate.surfaceFor(3, 6, 10, 10)
        )
        assertEquals(
            Blocks.STONE,
            EarthTemplate.surfaceFor(11, 12, 10, 10)
        )
        // Unchanged codes.
        assertEquals(
            Blocks.BASALT,
            EarthTemplate.surfaceFor(1, 99, 0, 0)
        )
        assertEquals(
            Blocks.GRAVEL,
            EarthTemplate.surfaceFor(4, 0, 0, 0)
        )
        assertEquals(
            Blocks.SNOW,
            EarthTemplate.surfaceFor(6, 0, 0, 0)
        )
        assertEquals(
            Blocks.GRAVEL,
            EarthTemplate.surfaceFor(0, 0, 0, 0)
        )
    }

    @Test
    fun glacierCrevassesAndEmbersSparse() {
        var ice = 0
        var snow = 0
        for (x in 0 until 200) for (z in 0 until 200) {
            when (EarthTemplate.surfaceFor(5, 0, x, z)) {
                Blocks.ICE -> ice++
                Blocks.SNOW -> snow++
                else -> throw AssertionError("glacier")
            }
        }
        // Crevasse stripes are a small minority.
        assertTrue(ice > 0 && ice < snow / 4)
        var ember = 0
        var basalt = 0
        for (x in 0 until 300) for (z in 0 until 300) {
            when (EarthTemplate.surfaceFor(8, 0, x, z)) {
                Blocks.EMBER_BLOCK -> ember++
                Blocks.BASALT -> basalt++
                else -> throw AssertionError("volcano")
            }
        }
        assertTrue(ember > 0 && ember < basalt / 50)
        // Deterministic: same column, same block.
        assertEquals(
            EarthTemplate.surfaceFor(5, 0, 37, 91),
            EarthTemplate.surfaceFor(5, 0, 37, 91)
        )
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("EarthTemplate.surfaceFor"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 549"))
        assertTrue(gradle.contains("versionName = \"6.398.0\""))
    }
}
