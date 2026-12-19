package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63580Test {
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
    fun directBounds() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Rail.kt").readText().contains("Direct bounds (v6.358.0)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Rail.kt").readText().contains("in BASE_UNSIGNED"))
        assertTrue(ren.contains("(state.health >= 1 && state.health < Survival.MAX_HEALTH)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 583"))
        assertTrue(gradle.contains(
            "versionName = \"6.432.0\""))
    }
}
