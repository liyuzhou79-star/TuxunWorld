package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63520Test {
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
    fun farRiverTowerBoundsDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("(h >= SEA + 2 && h <= SEA + 5)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("h in SEA + 2..SEA + 5"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("(h >= SEA + 1 && h <= SEA + 3)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 506"))
        assertTrue(gradle.contains(
            "versionName = \"6.355.0\""))
    }
}
