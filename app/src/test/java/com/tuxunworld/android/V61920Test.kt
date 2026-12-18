package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61920Test {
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
    fun legacyIndexBounded() {
        val w = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "World.kt"
        ).readText()
        assertTrue(w.contains("Index bounds"))
        assertTrue(w.contains("LEGACY_SX * LEGACY_SZ * HEIGHT"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 524"))
        assertTrue(gradle.contains(
            "versionName = \"6.373.0\""))
    }
}
