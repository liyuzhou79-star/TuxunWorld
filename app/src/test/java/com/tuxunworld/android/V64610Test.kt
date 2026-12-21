package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64610Test {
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
    fun nightKnee() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.contains("TILE_FX_LUT") /* superseded by LUT v6.499.0 */)
        assertTrue(!ren.contains("clamp(1.05 - uBright, 0.0, 0.6)"))
        assertTrue(!ren.contains("clamp(1.05 - uBright, 0.0, 0.55)"))
        assertTrue(!ren.contains("clamp(1.05 - uBright, 0.0, 0.50)"))

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 664"))
        assertTrue(gradle.contains(
            "versionName = \"6.513.0\""))
    }
}
