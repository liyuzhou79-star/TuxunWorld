package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63120Test {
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
    fun biomeBoundsHoist() {
        val s = repoFile(
            "app/src/main/java/com/tuxunworld/android/Survival.kt"
        ).readText()
        assertTrue(s.contains("Biome bounds hoist (v6.312.0)"))
        assertTrue(s.contains("temperature >= 0.36f"))
        assertTrue(!s.contains("temperature in 0.36f..0.68f"))
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(!ren.contains("(v6.311.0): tiles 119-122"))
        assertTrue(ren.contains("TILE_FX_LUT") /* superseded by LUT v6.499.0 */)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 660"))
        assertTrue(gradle.contains(
            "versionName = \"6.509.0\""))
    }
}
