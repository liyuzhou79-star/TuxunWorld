package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63480Test {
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
    fun worldGenBoundsDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("(hi >= SEA && hi <= SEA + 3)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("hi in SEA..SEA + 3"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("(roll >= 0.972f && roll <= 0.9885f)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 536"))
        assertTrue(gradle.contains(
            "versionName = \"6.385.0\""))
    }
}
