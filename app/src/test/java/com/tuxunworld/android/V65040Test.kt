package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V65040Test {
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
    fun earthCoarsePlayable() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(Earth1to1.heightOffset(8849f) > 180)
        assertTrue(Earth1to1.heightOffset(-10935f) < -90)
        assertTrue(Earth1to1.heightOffset(0f) == 0)
        assertTrue(kotlin.math.abs(Earth1to1.lonAtLocal(0) - 116.12) < 0.01)
        assertTrue(kotlin.math.abs(Earth1to1.latAtLocal(0) - 24.29) < 0.01)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 656"))
        assertTrue(gradle.contains(
            "versionName = \"6.505.0\""))
    }
}
