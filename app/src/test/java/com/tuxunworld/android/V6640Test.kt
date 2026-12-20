package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.64.0 New-ore glow. */
class V6640Test {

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
    fun oreEmission() {
        assertEquals(5, Lighting.emission(Blocks.AZURE_ORE))
        assertEquals(8, Lighting.emission(Blocks.STARLIGHT_ORE))
        assertEquals(5, Lighting.emission(Blocks.JADE_ORE))
        assertEquals(10, Lighting.emission(Blocks.YAO_DIAMOND_ORE))
        assertEquals(0, Lighting.emission(Blocks.COPPER_ORE))
        assertEquals(9, Lighting.emission(Blocks.EMBER_ORE))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 636"))
        assertTrue(gradle.contains("versionName = \"6.485.0\""))
    }
}
