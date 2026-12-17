package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61610Test {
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
    fun neighbourTablesStaticAndOrdered() {
        // W/E/N/S order pins the mask bits;
        // E/W/S/N pairs pin the border-hash index.
        assertArrayEquals(
            intArrayOf(-1, 1, 0, 0), Perf.NEIGHBOUR_DX
        )
        assertArrayEquals(
            intArrayOf(0, 0, -1, 1), Perf.NEIGHBOUR_DZ
        )
        assertArrayEquals(
            intArrayOf(1, 0, -1, 0, 0, 1, 0, -1),
            Perf.MESHED_NEIGHBOUR_OFFSETS
        )
        val rend = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt"
        ).readText()
        assertTrue(rend.contains("Perf.NEIGHBOUR_DX"))
        assertTrue(rend.contains("Perf.NEIGHBOUR_DZ"))
        assertTrue(rend.contains(
            "Perf.MESHED_NEIGHBOUR_OFFSETS"))
        assertFalse(rend.contains(
            "val dxs = intArrayOf(-1, 1, 0, 0)"))
        assertFalse(rend.contains(
            "val offsets = intArrayOf(1, 0, -1, 0"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 338"))
        assertTrue(gradle.contains(
            "versionName = \"6.187.0\""))
    }
}
