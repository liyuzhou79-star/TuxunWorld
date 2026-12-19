package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63540Test {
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
    fun chunkHeightBoundsDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("(hi >= SEA + 2 && hi <= SEA + 5)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("hi in SEA + 2..SEA + 5"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("(hi >= SEA + 1 && hi <= SEA + 3)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 547"))
        assertTrue(gradle.contains(
            "versionName = \"6.396.0\""))
    }
}
