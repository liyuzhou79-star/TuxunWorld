package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63500Test {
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
    fun inputRenderLanBoundsDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/MainActivity.kt").readText().contains("(code >= 4000 && code <= 4999)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/MainActivity.kt").readText().contains("code in 4000..4999"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/MainActivity.kt").readText().contains("(code >= 8000 && code <= 8999)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 535"))
        assertTrue(gradle.contains(
            "versionName = \"6.384.0\""))
    }
}
