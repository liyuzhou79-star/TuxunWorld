package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61460Test {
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
    fun treehouseSampling() {
        var found = 0
        var regions = 0
        for (seed in longArrayOf(650650L, 20261216L)) {
            val w = World(
                seed, generatorVersion = 65,
                exaggerated = true
            )
            val old = World(
                seed, generatorVersion = 42,
                exaggerated = true
            )
            for (rz in -8..8) for (rx in -8..8) {
                regions++
                assertTrue(old.treehouseCenter(rx, rz) == null)
                if (w.treehouseCenter(rx, rz) != null) {
                    found++
                }
            }
        }
        println("V61460 treehouses $found/$regions")
        assertTrue("found=$found", found >= 15)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 377"))
        assertTrue(gradle.contains(
            "versionName = \"6.226.0\""))
    }
}
