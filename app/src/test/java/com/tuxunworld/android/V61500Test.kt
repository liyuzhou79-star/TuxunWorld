package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61500Test {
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
    fun jungleAndMangroveFloor() {
        assertTrue(Blocks.isGroundCover(Blocks.BIG_LEAF))
        assertTrue(Blocks.isGroundCover(Blocks.REED))
        assertEquals(
            Blocks.LOG,
            Blocks.baseItem(Blocks.MANGROVE_ROOT)
        )
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "World.kt"
        ).readText()
        assertTrue(world.contains("Biome.JUNGLE -> if ("))
        assertTrue(world.contains("Biome.MANGROVE -> if ("))
        assertTrue(world.contains("generatorVersion >= 45"))
        assertTrue(world.contains("Blocks.BERRY_BUSH"))
        assertTrue(world.contains("Blocks.MANGROVE_ROOT"))
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt"
        ).readText()
        assertTrue(main.contains("generatorVersion = 45"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 304"))
        assertTrue(gradle.contains(
            "versionName = \"6.153.0\""))
    }
}
