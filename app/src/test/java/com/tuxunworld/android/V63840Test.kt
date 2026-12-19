package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63840Test {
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
    fun signalTwoPassSettle() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/Signal.kt"
        ).readText()
        assertTrue(src.contains("Two-pass settle (v6.384.0)"))
        assertTrue(!src.contains("component.entries.sortedBy"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 545"))
        assertTrue(gradle.contains(
            "versionName = \"6.394.0\""))
    }
}
