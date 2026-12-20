package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64610Test {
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
    fun nightKnee() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.split("Night knee (v6.461.0)").size == 3)
        assertTrue(!ren.contains("clamp(1.05 - uBright, 0.0, 0.6)"))
        assertTrue(!ren.contains("clamp(1.05 - uBright, 0.0, 0.55)"))
        assertTrue(!ren.contains("clamp(1.05 - uBright, 0.0, 0.50)"))

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 620"))
        assertTrue(gradle.contains(
            "versionName = \"6.469.0\""))
    }
}
