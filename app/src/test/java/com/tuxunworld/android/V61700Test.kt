package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61700Test {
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
    fun hudDrawScratchReuse() {
        val hud = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "HudView.kt"
        ).readText()
        assertTrue(hud.contains("buttonRectInto"))
        assertTrue(hud.contains("minimapRectInto"))
        assertTrue(hud.contains("bevelShiftedRect"))
        assertTrue(hud.contains("hudPathScratch"))
        assertTrue(hud.contains("minimapSampleScratch"))
        assertFalse(hud.contains("val path = Path()"))
        assertFalse(hud.contains("val scratch = IntArray(3)"))
        assertFalse(hud.contains("val shifted = RectF(rect)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 504"))
        assertTrue(gradle.contains(
            "versionName = \"6.353.0\""))
    }
}
