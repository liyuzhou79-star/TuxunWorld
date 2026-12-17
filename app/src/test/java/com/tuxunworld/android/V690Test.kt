package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.9.0 plant batch two: trunk materials + fluffy canopy. */
class V690Test {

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
    fun trunkTablePerBiome() {
        val trunks = Survival.Biome.entries
            .map { Plants.trunkBlockFor(it) }.toSet()
        assertTrue(trunks.contains(Blocks.PINE_LOG))
        assertTrue(trunks.contains(Blocks.CHERRY_LOG))
        assertTrue(trunks.contains(Blocks.MANGROVE_LOG))
        assertTrue(trunks.contains(Blocks.PALM_LOG))
        assertTrue(trunks.contains(Blocks.DEAD_LOG))
        assertTrue(trunks.contains(Blocks.LOG))
        assertEquals(
            Blocks.PINE_LOG,
            Plants.trunkBlockFor(Survival.Biome.CONIFER_FOREST)
        )
        assertEquals(
            Blocks.CHERRY_LOG,
            Plants.trunkBlockFor(Survival.Biome.CHERRY)
        )
        assertEquals(
            Blocks.DEAD_LOG,
            Plants.trunkBlockFor(Survival.Biome.VOLCANO)
        )
        for (b in listOf(
            Blocks.PINE_LOG, Blocks.CHERRY_LOG,
            Blocks.MANGROVE_LOG, Blocks.PALM_LOG,
            Blocks.DEAD_LOG
        )) {
            assertTrue(Blocks.NAMES.containsKey(b))
            assertTrue(Blocks.isSolid(b))
            assertEquals(1.6f, Blocks.hardness(b), 0.001f)
            assertEquals(b, Blocks.baseItem(b))
        }
        assertTrue(Plants.FLUFF_CHANCE in 0.1f..0.5f)
    }

    @Test
    fun wiringAndVersion690() {
        val world = src("World.kt")
        assertTrue(world.contains("Plants.trunkBlockFor(biome)"))
        assertTrue(world.contains("Plants.FLUFF_CHANCE"))
        assertTrue(world.contains("generatorVersion >= 37"))
        val textures = src("Textures.kt")
        assertTrue(textures.contains("const val ROWS = 25"))
        assertTrue(textures.contains("T_DEAD_LOG = 155"))
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 392"))
        assertTrue(gradle.contains("versionName = \"6.241.0\""))
    }
}
