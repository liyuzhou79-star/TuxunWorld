package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62810Test {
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
    fun awningRailArchNightGlow() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.contains("Awning rail arch night glow (v6.281.0)"))
        assertTrue(ren.contains("cutTile >= 135 && cutTile <= 137"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 570"))
        assertTrue(gradle.contains(
            "versionName = \"6.419.0\""))
    }
}
