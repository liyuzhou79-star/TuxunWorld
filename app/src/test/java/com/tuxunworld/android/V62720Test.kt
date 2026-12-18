package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62720Test {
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
    fun mapHighlightScanHoist() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/MapEngine.kt"
        ).readText()
        assertTrue(src.contains("Map highlight scan hoist (v6.272.0)"))
        assertTrue(src.contains("while (++i < outCount)"))
        assertTrue(!src.contains("out.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 509"))
        assertTrue(gradle.contains(
            "versionName = \"6.358.0\""))
    }
}
