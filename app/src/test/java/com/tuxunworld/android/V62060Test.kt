package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62060Test {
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
    fun dropDistancePacked() {
        // Floor with a hole 3 east: drop found at 3.
        val get = { x: Int, y: Int, z: Int ->
            when {
                y == 9 && x == 3 && z == 0 -> Blocks.AIR
                y == 9 -> Blocks.STONE
                else -> Blocks.AIR
            }
        }
        assertEquals(
            3,
            Fluid.dropDistance(
                Fluid.Kind.WATER, 0, 10, 0, 1, 0, get
            )
        )
        assertEquals(
            -1,
            Fluid.dropDistance(
                Fluid.Kind.WATER, 0, 10, 0, -1, 0, get
            )
        )
        val w = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Water.kt"
        ).readText()
        assertTrue(w.contains("candPacked"))
        assertTrue(!w.contains("BooleanArray(81)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 612"))
        assertTrue(gradle.contains(
            "versionName = \"6.461.0\""))
    }
}
