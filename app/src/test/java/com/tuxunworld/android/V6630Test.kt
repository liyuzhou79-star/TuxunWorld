package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.63.0 Drop-table gaps. */
class V6630Test {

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
    fun topsoilAndSnowDrops() {
        assertEquals(
            Blocks.DIRT.toInt(), Drops.yieldFor(Blocks.RAIN_GRASS)
        )
        assertEquals(
            Blocks.DIRT.toInt(), Drops.yieldFor(Blocks.MYCELIUM)
        )
        assertEquals(
            Blocks.SNOW.toInt(), Drops.yieldFor(Blocks.SNOW_LAYER)
        )
        assertEquals(
            Blocks.DIRT.toInt(), Drops.yieldFor(Blocks.GRASS)
        )
        assertNull(Drops.yieldFor(Blocks.BEDROCK))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 654"))
        assertTrue(gradle.contains("versionName = \"6.503.0\""))
    }
}
