package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.15.0 heritage zones + generation fast path. */
class V6150Test {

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
    fun heritageBakeAndFastPathWiring() {
        val bake = repoFile("tools/bake_beijing.py").readText()
        assertTrue(bake.contains("HERITAGE_ZONES"))
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("Interior column fast path"))
        // Assets still bounded.
        assertTrue(
            repoFile("app/src/main/assets/earth/beijing_ring2")
                .length() in 300_000..900_000
        )
        assertTrue(
            repoFile("app/src/main/assets/earth/beijing_ring5")
                .length() in 800_000..2_200_000
        )
    }

    @Test
    fun interiorColumnStillSolid() {
        BeijingTemplate.injectForTest()
        try {
            val w = World(
                7L, generatorVersion = 37,
                earthTemplate = EarthTemplate.BEIJING
            )
            val ground = BeijingTemplate.GROUND + w.yOffset
            val data = w.generateChunkData(0, 0)
            assertEquals(
                Blocks.GOV_FACADE,
                data.getLocal(0, ground + 30, 0)
            )
            assertEquals(
                Blocks.ROOF_FLAT,
                data.getLocal(0, ground + 68, 0)
            )
        } finally {
            BeijingTemplate.clearForTest()
        }
    }

    @Test
    fun versionPins615() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 371"))
        assertTrue(gradle.contains("versionName = \"6.220.0\""))
    }
}
