package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62140Test {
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
    fun hudTrigDedup() {
        val hud = repoFile(
            "app/src/main/java/com/tuxunworld/android/HudView.kt"
        ).readText()
        assertTrue(hud.contains("val ux = dx / dist"))
        assertTrue(!hud.contains("atan2(dz, dx)"))
        assertTrue(hud.contains("Jitter phase rotation"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 463"))
        assertTrue(gradle.contains(
            "versionName = \"6.312.0\""))
    }
}
