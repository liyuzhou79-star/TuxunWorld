package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61450Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(
            System.getProperty("user.dir")
        )
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    @Test
    fun surfaceAttachBlocks() {
        assertEquals(
            Blocks.STONE,
            Blocks.baseItem(Blocks.MOSS_STONE)
        )
        assertEquals(
            Blocks.SHELL_SAND,
            Blocks.baseItem(Blocks.SHELL_SAND)
        )
        assertEquals(
            Blocks.DIRT,
            Blocks.baseItem(Blocks.MUSHROOM_DIRT)
        )
        assertEquals(
            Items.STICK,
            Blocks.baseItem(Blocks.TWIG_DIRT)
        )
        assertEquals("苔藓石", Blocks.NAMES[Blocks.MOSS_STONE])
        assertEquals("贝壳沙", Blocks.NAMES[Blocks.SHELL_SAND])
        assertTrue(Blocks.PLACEABLE.contains(Blocks.MOSS_STONE))
        assertTrue(Blocks.PLACEABLE.contains(Blocks.SHELL_SAND))
        assertTrue(Textures.tileFor(Blocks.MOSS_STONE, 2) == 186)
        assertTrue(Textures.tileFor(Blocks.TWIG_DIRT, 2) == 189)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 409"))
        assertTrue(gradle.contains(
            "versionName = \"6.258.0\""))
    }
}
