package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61440Test {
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
    fun giantTreeEveryForestBiome() {
        val forests = listOf(
            Survival.Biome.PLAINS, Survival.Biome.JUNGLE,
            Survival.Biome.RAINFOREST,
            Survival.Biome.OAK_FOREST,
            Survival.Biome.CONIFER_FOREST,
            Survival.Biome.CHERRY, Survival.Biome.MAPLE,
            Survival.Biome.BAMBOO, Survival.Biome.SAVANNA,
            Survival.Biome.GRASSLAND,
            Survival.Biome.FLOWER_PLAINS,
            Survival.Biome.SWAMP, Survival.Biome.WETLAND,
            Survival.Biome.MANGROVE, Survival.Biome.MEADOW,
            Survival.Biome.TUNDRA
        )
        for (b in forests) {
            assertTrue("$b", GiantTree.species(b) != null)
        }
        assertEquals(
            Blocks.CHERRY_LEAVES,
            GiantTree.species(Survival.Biome.CHERRY)!![0]
        )
        assertEquals(
            Blocks.PINE_LOG,
            GiantTree.species(
                Survival.Biome.CONIFER_FOREST
            )!![1]
        )
        for (b in listOf(
            Survival.Biome.DESERT, Survival.Biome.SNOW,
            Survival.Biome.GLACIER, Survival.Biome.VOLCANO,
            Survival.Biome.BLACK_SAND
        )) {
            assertTrue("$b", GiantTree.species(b) == null)
        }
        assertTrue(
            GiantTree.density(true, true) >
                GiantTree.density(true, false)
        )
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 304"))
        assertTrue(gradle.contains(
            "versionName = \"6.153.0\""))
    }
}
