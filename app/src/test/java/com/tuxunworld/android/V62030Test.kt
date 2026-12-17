package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62030Test {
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
    fun stepIntoMatchesStep() {
        // Water source over air falls one cell.
        val grid = HashMap<Long, Int>()
        fun key(x: Int, y: Int, z: Int) =
            (x.toLong() shl 40) or (y.toLong() shl 20) or
                (z.toLong() and 0xFFFFF)
        grid[key(0, 10, 0)] = Blocks.WATER
        grid[key(0, 9, 0)] = Blocks.AIR
        val get = { x: Int, y: Int, z: Int ->
            grid[key(x, y, z)] ?: Blocks.STONE
        }
        val listed = Fluid.step(0, 10, 0, get)
        val buf = IntArray(20)
        val n = Fluid.stepInto(0, 10, 0, get, buf)
        assertEquals(listed.size, n)
        for (i in 0 until n) {
            for (j in 0 until 4) {
                assertEquals(listed[i][j], buf[i * 4 + j])
            }
        }
        val r = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt"
        ).readText()
        assertTrue(r.contains("fluidChangeScratch"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 404"))
        assertTrue(gradle.contains(
            "versionName = \"6.253.0\""))
    }
}
