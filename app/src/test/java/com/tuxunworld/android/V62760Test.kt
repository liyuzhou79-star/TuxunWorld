package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62760Test {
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
    fun shiftScanHoist() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(src.contains("Shift scan hoist (v6.276.0)"))
        assertTrue(src.contains("while (++pi < packedCount)"))
        assertTrue(src.contains("while (++oi < oldCount)"))
        assertTrue(src.contains("while (++ti < topCount)"))
        assertTrue(!src.contains("packed.indices"))
        assertTrue(!src.contains("old.indices"))
        assertTrue(!src.contains("columnTops.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 517"))
        assertTrue(gradle.contains(
            "versionName = \"6.366.0\""))
    }
}
