package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61490Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    @Test
    fun plantsAndSurfaceSoundRight() {
        for (b in listOf(
            Blocks.CLOVER_PATCH, Blocks.DESERT_BLOOM,
            Blocks.SNOWDROP, Blocks.CANYON_AGAVE,
            Blocks.FLOWER_YELLOW, Blocks.FLOWER_BLUE,
            Blocks.MUSHROOM_RED, Blocks.MUSHROOM_BROWN,
            Blocks.DEAD_BUSH, Blocks.REED,
            Blocks.RAIN_FLOWER, Blocks.BERRY_BUSH,
            Blocks.CACTUS
        )) {
            assertEquals(
                "leaf $b", SoundFx.MAT_LEAF,
                SoundFx.materialOf(b)
            )
        }
        assertEquals(
            SoundFx.MAT_SAND,
            SoundFx.materialOf(Blocks.SHELL_SAND)
        )
        assertEquals(
            SoundFx.MAT_SOIL,
            SoundFx.materialOf(Blocks.MUSHROOM_DIRT)
        )
        assertEquals(
            SoundFx.MAT_SOIL,
            SoundFx.materialOf(Blocks.TWIG_DIRT)
        )
        assertEquals(
            SoundFx.MAT_STONE,
            SoundFx.materialOf(Blocks.MOSS_STONE)
        )
        assertEquals(
            2.6f, Blocks.hardness(Blocks.MOSS_STONE),
            0.001f
        )
        assertEquals(
            Blocks.STONE,
            Blocks.baseItem(Blocks.MOSS_STONE)
        )
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 491"))
        assertTrue(gradle.contains(
            "versionName = \"6.340.0\""))
    }
}
