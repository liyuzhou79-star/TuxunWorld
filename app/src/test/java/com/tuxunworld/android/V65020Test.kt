package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V65020Test {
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
    fun earthCoverColors() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(Earth1to1.coverColorArgb(10) == 0xFF1E5C2E.toInt())
        assertTrue(Earth1to1.coverColorArgb(60) == 0xFFD6B26A.toInt())
        assertTrue(Earth1to1.coverColorArgb(70) == 0xFFF2F4F6.toInt())
        assertTrue(Earth1to1.coverColorArgb(95) == 0xFF14452E.toInt())
        assertTrue(Earth1to1.coverColorArgb(999) == 0xFF6E9A4E.toInt())
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 662"))
        assertTrue(gradle.contains(
            "versionName = \"6.511.0\""))
    }
}
