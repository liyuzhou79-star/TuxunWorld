package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62780Test {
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
    fun roomScanHoist() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/Structures.kt"
        ).readText()
        assertTrue(src.contains("Room scan hoist (v6.278.0)"))
        assertTrue(src.contains("while (++i < roomCount)"))
        assertTrue(!src.contains("rooms.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 549"))
        assertTrue(gradle.contains(
            "versionName = \"6.398.0\""))
    }
}
