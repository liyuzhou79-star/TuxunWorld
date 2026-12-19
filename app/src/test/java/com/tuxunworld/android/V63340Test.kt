package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63340Test {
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
    fun structureVillagerPistonBoundsDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Structures.kt").readText().contains("u < 0 || u >= W"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Structures.kt").readText().contains("!in"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Villager.kt").readText().contains("index !in"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Piston.kt").readText().contains("cy !in"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 575"))
        assertTrue(gradle.contains(
            "versionName = \"6.424.0\""))
    }
}
