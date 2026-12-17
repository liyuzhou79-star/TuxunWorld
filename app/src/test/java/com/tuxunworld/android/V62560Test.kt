package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62560Test {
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
    fun sectionScanHoist() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("Section scan hoist (v6.256.0)"))
        assertTrue(world.contains("while (++i < secCount)"))
        assertTrue(world.contains("while (++sectionIndex < secCount)"))
        assertTrue(!world.contains("sections.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 409"))
        assertTrue(gradle.contains(
            "versionName = \"6.258.0\""))
    }
}
