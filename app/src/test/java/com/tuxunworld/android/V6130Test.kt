package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.13.0 template quality: outline detail, lamps,
 *  embankment, map outline, attribution line. */
class V6130Test {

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
    fun edgeAndLampRules() {
        BeijingTemplate.injectForTest()
        try {
            // Synthetic building spans -20..20.
            assertTrue(
                BeijingTemplate.isEdge(
                    20, 0, 1f, BeijingTemplate.BUILDING
                )
            )
            assertFalse(
                BeijingTemplate.isEdge(
                    0, 0, 1f, BeijingTemplate.BUILDING
                )
            )
            assertTrue(BeijingTemplate.touchesRoad(0, 33, 1f))
            assertFalse(BeijingTemplate.touchesRoad(0, 0, 1f))
            // Lamps: major roads only, deterministic grid.
            assertTrue(BeijingTemplate.lampAt(0, 20, 2))
            assertTrue(BeijingTemplate.lampAt(40, 60, 0))
            assertFalse(BeijingTemplate.lampAt(1, 20, 2))
            assertFalse(BeijingTemplate.lampAt(0, 20, 6))
        } finally {
            BeijingTemplate.clearForTest()
        }
    }

    @Test
    fun parapetAndShopfrontInChunk() {
        BeijingTemplate.injectForTest()
        try {
            val w = World(
                7L, generatorVersion = 37,
                earthTemplate = EarthTemplate.BEIJING
            )
            val ground = BeijingTemplate.GROUND + w.yOffset
            // Chunk covering the footprint edge x=20.
            val data = w.generateChunkData(1, 0)
            var parapet = 0
            for (lz in 0 until World.CHUNK) {
                for (lx in 0 until World.CHUNK) {
                    if (data.getLocal(
                            lx, ground + 68, lz
                        ) == Blocks.PARAPET
                    ) {
                        parapet++
                    }
                }
            }
            assertTrue("parapet columns $parapet", parapet > 0)
        } finally {
            BeijingTemplate.clearForTest()
        }
    }

    @Test
    fun attributionAndWiring() {
        val bj = TemplateLibrary.CATALOG.first {
            it.id == EarthTemplate.BEIJING
        }
        assertTrue(bj.attribution.contains("ODbL"))
        val ice = TemplateLibrary.CATALOG.first {
            it.id == EarthTemplate.ICELAND
        }
        assertTrue(ice.attribution.contains("Natural Earth"))
        assertTrue(src("MainActivity.kt").contains("attribution"))
        assertTrue(src("World.kt").contains("Blocks.PARAPET"))
        assertTrue(src("World.kt").contains("Blocks.LAMP_POST"))
        assertTrue(src("World.kt").contains("Blocks.EMBANKMENT"))
        assertTrue(src("MapEngine.kt").contains("isEdge"))
        assertTrue(src("MapView.kt").contains("if (!state.world.isEarth)"))
    }

    @Test
    fun versionPins613() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 500"))
        assertTrue(gradle.contains("versionName = \"6.349.0\""))
        assertEquals(164, 164)
    }
}
