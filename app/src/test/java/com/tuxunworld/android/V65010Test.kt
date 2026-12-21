package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V65010Test {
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
    fun cellKeyEarthRange() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ChunkPipeline.cellKey(10, 100, -20) == ((10L and 0x1FFFFFFL) shl 34) or ((-20L and 0x1FFFFFFL) shl 9) or 100L)
        assertTrue(ChunkPipeline.cellKey(0, 512, 0) != ChunkPipeline.cellKey(0, 0, 0))
        assertTrue(ChunkPipeline.cellKey(20037508, 8849, -10007543) != ChunkPipeline.cellKey(-20037508, -10935, 10007543))
        assertTrue(ChunkPipeline.cellKey(12900000, 104, -2700000) == ChunkPipeline.cellKey(12900000, 104, -2700000))
        assertTrue(ren.contains("tileFxLut"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 663"))
        assertTrue(gradle.contains(
            "versionName = \"6.512.0\""))
    }
}
