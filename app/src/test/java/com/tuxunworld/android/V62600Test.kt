package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62600Test {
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
    fun mapColorScanHoist() {
        val map = repoFile(
            "app/src/main/java/com/tuxunworld/android/MapView.kt"
        ).readText()
        assertTrue(map.contains("Map color scan hoist (v6.260.0)"))
        assertTrue(map.contains("while (++i < colorCount)"))
        assertTrue(!map.contains("colors.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 510"))
        assertTrue(gradle.contains(
            "versionName = \"6.359.0\""))
    }
}
