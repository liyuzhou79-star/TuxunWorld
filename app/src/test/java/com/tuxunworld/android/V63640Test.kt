package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63640Test {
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
    fun fpsCapDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(Perf.isFpsCap(144))
        assertTrue(!Perf.isFpsCap(30))
        assertTrue(Perf.nextFpsCap(144) == 0)
        assertTrue(Perf.nextFpsCap(0) == 60)
        assertTrue(Perf.nextFpsCap(999) == 60)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 527"))
        assertTrue(gradle.contains(
            "versionName = \"6.376.0\""))
    }
}
