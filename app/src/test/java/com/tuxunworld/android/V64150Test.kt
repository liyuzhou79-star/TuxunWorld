package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64150Test {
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
    fun rainforestGlint() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.split("Rainforest glint (v6.415.0)").size == 3)
        assertTrue(ren.split("cutTile == 64 || cutTile == 68 || cutTile == 76 || cutTile == 77 || cutTile == 78 || cutTile == 141").size >= 3)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 644"))
        assertTrue(gradle.contains(
            "versionName = \"6.493.0\""))
    }
}
