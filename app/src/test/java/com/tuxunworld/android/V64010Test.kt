package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64010Test {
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
    fun desertDoorGlint() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.split("Desert door glint (v6.401.0)").size == 3)
        assertTrue(ren.split("cutTile == 20 || cutTile == 21 || cutTile == 25 || cutTile == 26 || cutTile == 29 || cutTile == 31").size >= 3)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 596"))
        assertTrue(gradle.contains(
            "versionName = \"6.445.0\""))
    }
}
