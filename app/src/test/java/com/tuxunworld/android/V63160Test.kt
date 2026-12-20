package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63160Test {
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
    fun boundsHoistIII() {
        val s = repoFile(
            "app/src/main/java/com/tuxunworld/android/Survival.kt"
        ).readText()
        assertTrue(s.contains("Bounds hoist III (v6.316.0)"))
        assertTrue(s.contains("temp >= 0.38f"))
        assertTrue(!s.contains("temp in 0.38f..0.86f"))
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(!ren.contains("(v6.311.0): tiles 119-122"))
        assertTrue(ren.contains("TILE_FX_LUT") /* superseded by LUT v6.499.0 */)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 651"))
        assertTrue(gradle.contains(
            "versionName = \"6.500.0\""))
    }
}
