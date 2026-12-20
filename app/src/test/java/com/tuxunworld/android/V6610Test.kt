package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.61.0 Building-variant sound materials. */
class V6610Test {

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
    fun buildingMaterials() {
        // 194 wool, 209 carpet, 203 window, 216 cyan
        // glass, 229 table, 198 roof tile (stone).
        assertEquals(SoundFx.MAT_SOIL, SoundFx.materialOf(194))
        assertEquals(SoundFx.MAT_SOIL, SoundFx.materialOf(209))
        assertEquals(SoundFx.MAT_GLASS, SoundFx.materialOf(203))
        assertEquals(SoundFx.MAT_GLASS, SoundFx.materialOf(216))
        assertEquals(SoundFx.MAT_WOOD, SoundFx.materialOf(229))
        assertEquals(SoundFx.MAT_STONE, SoundFx.materialOf(198))
        assertEquals(
            SoundFx.MAT_STONE, SoundFx.materialOf(Blocks.STONE)
        )
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 633"))
        assertTrue(gradle.contains("versionName = \"6.482.0\""))
    }
}
