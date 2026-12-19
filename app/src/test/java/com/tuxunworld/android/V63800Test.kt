package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63800Test {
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
    fun depthBandDirectWhen() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(src.contains("Direct when (v6.380.0)"))
        assertTrue(!src.contains("DEPTHS.indexOf"))
        assertTrue(!src.contains("depth in DEPTHS"))
        assertEquals(0, TerrainScale.depthBand(false, 10f))
        assertEquals(0, TerrainScale.depthBand(true, 0.3f))
        assertEquals(1, TerrainScale.depthBand(true, 1f))
        assertEquals(2, TerrainScale.depthBand(true, 3f))
        assertEquals(3, TerrainScale.depthBand(true, 6f))
        assertEquals(4, TerrainScale.depthBand(true, 6.01f))
        assertEquals(15, TerrainScale.clampDepth(15))
        assertEquals(128, TerrainScale.clampDepth(144))
        assertEquals(160, TerrainScale.clampDepth(145))
        assertEquals(160, TerrainScale.clampDepth(184))
        assertEquals(208, TerrainScale.clampDepth(200))
        assertEquals(256, TerrainScale.clampDepth(284))
        assertEquals(312, TerrainScale.clampDepth(9999))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 591"))
        assertTrue(gradle.contains(
            "versionName = \"6.440.0\""))
    }
}
