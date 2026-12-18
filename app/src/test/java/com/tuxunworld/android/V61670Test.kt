package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61670Test {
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
    fun hotbarDrawZeroAlloc() {
        val hud = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "HudView.kt"
        ).readText()
        assertFalse(hud.contains("state.hotbar + listOf"))
        assertTrue(hud.contains("hotbarRectInto"))
        assertTrue(hud.contains("hotbarSlotRect"))
        assertTrue(hud.contains("hotbarMarkPath"))
        assertTrue(hud.contains("0..state.hotbar.size"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 471"))
        assertTrue(gradle.contains(
            "versionName = \"6.320.0\""))
    }
}
