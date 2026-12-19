package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62880Test {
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
    fun layerFillScanHoist() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(src.contains("Layer fill scan hoist (v6.288.0)"))
        assertTrue(src.contains("while (++li < layerCount)"))
        assertTrue(!src.contains("layers.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 593"))
        assertTrue(gradle.contains(
            "versionName = \"6.442.0\""))
    }
}
