package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.7.0 plant overhaul batch one. */
class V660Test {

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

    private fun src(name: String): String = repoFile(
        "app/src/main/java/com/tuxunworld/android/$name"
    ).readText()

    @Test
    fun leafHueTableHealthy() {
        // Green canopies avoid the dirty 70-90 band
        // (savanna olive is the one deliberate exception).
        for (b in Survival.Biome.entries) {
            val hue = Plants.leafHue(b)
            assertTrue("$b hue=$hue", hue in 0..359)
            if (b != Survival.Biome.CHERRY &&
                b != Survival.Biome.MAPLE &&
                b != Survival.Biome.SAVANNA
            ) {
                assertTrue(
                    "$b hue=$hue", hue in 110..155
                )
            }
        }
        assertEquals(338, Plants.leafHue(Survival.Biome.CHERRY))
        assertEquals(24, Plants.leafHue(Survival.Biome.MAPLE))
        assertTrue(
            Plants.leafHue(Survival.Biome.CONIFER_FOREST) >
                Plants.leafHue(Survival.Biome.PLAINS)
        )
    }

    @Test
    fun sheddingBlocksAndColors() {
        assertTrue(Plants.shedsLeaves(Blocks.LEAVES))
        assertTrue(Plants.shedsLeaves(Blocks.CHERRY_LEAVES))
        assertTrue(Plants.shedsLeaves(Blocks.MAPLE_LEAVES))
        assertFalse(Plants.shedsLeaves(Blocks.LOG))
        assertFalse(Plants.shedsLeaves(Blocks.STONE))
        val colors = listOf(
            Blocks.LEAVES, Blocks.LEAVES_DARK,
            Blocks.LEAVES_LIGHT, Blocks.CHERRY_LEAVES,
            Blocks.MAPLE_LEAVES
        ).map { Plants.leafParticleColor(it) }
        assertEquals(5, colors.toSet().size)
        assertTrue(Plants.SHED_FALL_SPEED < 1f)
        assertTrue(Plants.SHED_INTERVAL > 0f)
    }

    @Test
    fun wiringAndVersion660() {
        val renderer = src("Renderer.kt")
        assertTrue(renderer.contains("shedLeaves()"))
        assertTrue(renderer.contains("Plants.shedsLeaves"))
        assertTrue(renderer.contains("Plants.SHED_SWAY"))
        val textures = src("Textures.kt")
        assertTrue(textures.contains("Leaf clusters (v6.6.0)"))
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 307"))
        assertTrue(gradle.contains("versionName = \"6.156.0\""))
    }
}
