package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62120Test {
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
    fun perFrameZeroAlloc() {
        val hud = repoFile(
            "app/src/main/java/com/tuxunworld/android/HudView.kt"
        ).readText()
        assertTrue(hud.contains("HEART_ROWS"))
        assertTrue(hud.contains("val heartRows = HEART_ROWS"))
        assertTrue(!hud.contains("val heartRows = arrayOf"))
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.contains("anisoMaxCache"))
        assertTrue(!ren.contains("val maxAniso = FloatArray(1)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 551"))
        assertTrue(gradle.contains(
            "versionName = \"6.400.0\""))
    }
}
