package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62100Test {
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
    fun creativeSingleRowAndBamboo() {
        assertEquals(
            CreativeBag.TAB_ALL,
            CreativeBag.SINGLE_TABS.first().id
        )
        assertEquals(10, CreativeBag.SINGLE_TABS.size)
        assertEquals(
            CreativeBag.SINGLE_TABS.size,
            CreativeBag.SINGLE_TABS.map { it.id }.distinct().size
        )
        assertTrue(CreativeBag.GRID_BATCH_ROWS in 4..12)
        assertNull(
            GiantTree.species(Survival.Biome.BAMBOO, true)
        )
        assertTrue(
            GiantTree.species(Survival.Biome.BAMBOO, false) != null
        )
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt"
        ).readText()
        assertTrue(main.contains("creativeTab = CreativeBag.TAB_ALL"))
        assertTrue(main.contains("appendCreativeRows"))
        assertTrue(main.contains("generatorVersion = 65"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 561"))
        assertTrue(gradle.contains("versionName = \"6.410.0\""))
    }
}
