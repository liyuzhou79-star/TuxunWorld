package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64040Test {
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
    fun hudEncodeManual() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/PanelLogic.kt").readText().contains("Manual build (v6.404.0)"))
        assertTrue(HudLayout.encodeLayout(floatArrayOf(1f, -2f, 3f)) == "1,-2,3")
        assertTrue(HudLayout.encodeLayout(FloatArray(0)).isEmpty())
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 572"))
        assertTrue(gradle.contains(
            "versionName = \"6.421.0\""))
    }
}
