package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62980Test {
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
    fun mapBoundsHoist() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/MapView.kt"
        ).readText()
        assertTrue(src.contains("Map bounds hoist (v6.298.0)"))
        assertTrue(src.contains("id - 1 < biomes.size"))
        assertTrue(src.contains("index < rows.size"))
        assertTrue(!src.contains(".indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 502"))
        assertTrue(gradle.contains(
            "versionName = \"6.351.0\""))
    }
}
