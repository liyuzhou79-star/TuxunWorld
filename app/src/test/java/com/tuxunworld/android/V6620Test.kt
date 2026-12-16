package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.62.0 Tool-affinity gaps. */
class V6620Test {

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
    fun softGroundAndWood() {
        for (b in listOf(
            Blocks.STAR_SAND, Blocks.SNOW_LAYER,
            Blocks.MYCELIUM, Blocks.RAIN_GRASS
        )) {
            assertEquals(
                "block $b", 3.2f,
                Items.digMultiplier(Items.STONE_HOE, b), 0.001f
            )
            assertEquals("锄挖更快", UiLogic.toolHint(b))
        }
        for (b in listOf(Blocks.BAMBOO, Blocks.STUMP)) {
            assertEquals(
                "block $b", 4.2f,
                Items.digMultiplier(Items.STONE_AXE, b), 0.001f
            )
            assertEquals("斧砍更快", UiLogic.toolHint(b))
        }
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 293"))
        assertTrue(gradle.contains("versionName = \"6.142.0\""))
    }
}
