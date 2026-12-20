package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63400Test {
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
    fun structureStairTowerBoundsDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Structures.kt").readText().contains("(u >= 57 && u <= 71)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Structures.kt").readText().contains("u in 57..71"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Structures.kt").readText().contains("(dy >= slab + 1 && dy <= slab + 7)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 660"))
        assertTrue(gradle.contains(
            "versionName = \"6.509.0\""))
    }
}
