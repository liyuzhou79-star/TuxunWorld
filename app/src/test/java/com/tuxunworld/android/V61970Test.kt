package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61970Test {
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
    fun flowQueuePacked() {
        // cellKey round-trip at the sign edges.
        for (v in intArrayOf(0, 1, -1, 10000000,
            -10000000, 16777215, -16777215)) {
            val k = ChunkPipeline.cellKey(v, 511, -v)
            val x = ((k shr 34).toInt() shl 7) shr 7
            val z = (((k shr 9) and 0x1FFFFFFL)
                .toInt() shl 7) shr 7
            assertEquals(v, x)
            assertEquals(-v, z)
            assertEquals(511, (k and 0x1FFL).toInt())
        }
        val r = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt"
        ).readText()
        assertTrue(r.contains("ArrayDeque<Long>()"))
        assertTrue(r.contains("flowKeyX"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 463"))
        assertTrue(gradle.contains(
            "versionName = \"6.312.0\""))
    }
}
