package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62680Test {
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
    fun lightSeedScanHoist() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/Lighting.kt"
        ).readText()
        assertTrue(src.contains("Light seed scan hoist (v6.268.0)"))
        assertTrue(src.contains("while (++idx < blockCount)"))
        assertTrue(!src.contains("field.blocks.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 441"))
        assertTrue(gradle.contains(
            "versionName = \"6.290.0\""))
    }
}
