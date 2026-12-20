package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64090Test {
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
    fun forestGlint() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.split("Forest glint (v6.409.0)").size == 3)
        assertTrue(ren.split("cutTile == 5 || cutTile == 6 || cutTile == 7 || cutTile == 65 || cutTile == 66 || cutTile == 70").size >= 3)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 624"))
        assertTrue(gradle.contains(
            "versionName = \"6.473.0\""))
    }
}
