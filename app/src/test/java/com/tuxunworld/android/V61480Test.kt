package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61480Test {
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
    fun fourBiomesGetOwnPlants() {
        val plants = listOf(
            Blocks.CLOVER_PATCH, Blocks.DESERT_BLOOM,
            Blocks.SNOWDROP, Blocks.CANYON_AGAVE
        )
        assertEquals(listOf(362, 363, 364, 365), plants)
        assertEquals("三叶草丛", Blocks.NAMES[362])
        assertEquals("沙漠花", Blocks.NAMES[363])
        assertEquals("雪滴花", Blocks.NAMES[364])
        assertEquals("峡谷龙舌兰", Blocks.NAMES[365])
        for (b in plants) {
            assertTrue(Blocks.isGroundCover(b))
            assertFalse(Blocks.isSolid(b))
            assertTrue(Blocks.isTransparent(b))
            assertEquals(b, Blocks.baseItem(b))
            assertTrue(Blocks.PLACEABLE.contains(b))
            assertEquals(0.25f, Blocks.hardness(b), 0.001f)
            assertTrue(Blocks.shapeBoxes(b).size >= 3)
            assertTrue(Blocks.color(b) != 0xFFFFFFFF.toInt())
        }
        assertEquals(25, Textures.ROWS)
        assertEquals(190, Textures.tileFor(362, 4))
        assertEquals(191, Textures.tileFor(363, 4))
        assertEquals(192, Textures.tileFor(364, 4))
        assertEquals(193, Textures.tileFor(365, 4))
    }

    @Test
    fun generator44AndNativeUv() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "World.kt"
        ).readText()
        for (name in listOf(
            "CLOVER_PATCH", "DESERT_BLOOM",
            "SNOWDROP", "CANYON_AGAVE"
        )) {
            assertTrue(name, world.contains(
                "Blocks.$name"
            ))
        }
        assertTrue(world.contains("generatorVersion >= 44"))
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt"
        ).readText()
        assertTrue(main.contains("generatorVersion = 65"))
        val cpp = repoFile("app/src/main/cpp/tuxunui.cpp")
            .readText()
        assertTrue(cpp.contains("row / 25.0f"))
        assertFalse(cpp.contains("row / 18.0f"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 652"))
        assertTrue(gradle.contains(
            "versionName = \"6.501.0\""))
    }
}
