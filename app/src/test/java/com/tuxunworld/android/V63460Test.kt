package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63460Test {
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
    fun structureTailBoundsDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Structures.kt").readText().contains("(dy >= -13 && dy <= -11)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Structures.kt").readText().contains("dy in -13..-11"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Structures.kt").readText().contains("(r2 >= 50 && r2 <= 81)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 522"))
        assertTrue(gradle.contains(
            "versionName = \"6.371.0\""))
    }
}
