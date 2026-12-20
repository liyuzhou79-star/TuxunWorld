package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64070Test {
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
    fun plankBrickGlint() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.split("Plank brick glint (v6.407.0)").size == 3)
        assertTrue(ren.split("cutTile == 8 || cutTile == 10 || cutTile == 14 || cutTile == 17 || cutTile == 30 || cutTile == 32").size >= 3)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 627"))
        assertTrue(gradle.contains(
            "versionName = \"6.476.0\""))
    }
}
