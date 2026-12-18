package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62090Test {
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
    fun cornerGridReused() {
        val cells = HashMap<Triple<Int, Int, Int>, Int>()
        cells[Triple(0, 10, 0)] = Blocks.WATER
        val get = { x: Int, y: Int, z: Int ->
            cells[Triple(x, y, z)] ?: Blocks.AIR
        }
        val out = FloatArray(4)
        Fluid.cornerHeights(0, 10, 0, get, out)
        for (h in out) assertEquals(0.88f, h, 0.0001f)
        // Second call reuses the scratch grid; no stale
        // heights leak into a dry cell.
        Fluid.cornerHeights(5, 10, 5, get, out)
        for (h in out) assertEquals(1f, h, 0.0001f)
        Fluid.cornerHeights(0, 10, 0, get, out)
        for (h in out) assertEquals(0.88f, h, 0.0001f)
        val water = repoFile(
            "app/src/main/java/com/tuxunworld/android/Water.kt"
        ).readText()
        assertTrue(water.contains("cornerGridScratch"))
        assertFalse(water.contains("val grid = FloatArray(9)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 535"))
        assertTrue(gradle.contains(
            "versionName = \"6.384.0\""))
    }
}
