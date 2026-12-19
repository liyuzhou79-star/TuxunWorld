package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61730Test {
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
    fun hudLayoutAndHitZeroAlloc() {
        val hud = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "HudView.kt"
        ).readText()
        assertTrue(hud.contains("layoutOffX"))
        assertTrue(hud.contains("layoutOffY"))
        assertTrue(hud.contains("HIT_ROLES"))
        assertTrue(hud.contains("hitRectScratch"))
        assertFalse(hud.contains("layoutOff(8).first"))
        assertFalse(hud.contains("layoutOff(9).first"))
        assertFalse(hud.contains("for (role in listOf("))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 569"))
        assertTrue(gradle.contains(
            "versionName = \"6.418.0\""))
    }
}
