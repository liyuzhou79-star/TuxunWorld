package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62800Test {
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
    fun modeScanHoist() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/Perf.kt"
        ).readText()
        assertTrue(src.contains("Mode scan hoist (v6.280.0)"))
        assertTrue(src.contains("while (++i < modeCount)"))
        assertTrue(!src.contains("modes.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 510"))
        assertTrue(gradle.contains(
            "versionName = \"6.359.0\""))
    }
}
