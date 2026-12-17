package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62540Test {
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
    fun panelScanHoist() {
        val panel = repoFile(
            "app/src/main/java/com/tuxunworld/android/PanelLogic.kt"
        ).readText()
        assertTrue(panel.contains("Panel scan hoist (v6.254.0)"))
        assertTrue(panel.contains("while (++i < panelCount)"))
        assertTrue(panel.contains("while (++rareI < RARE_NAMES.size)"))
        assertTrue(!panel.contains("for (i in panel.indices)"))
        assertTrue(!panel.contains("for (i in RARE_NAMES.indices)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 405"))
        assertTrue(gradle.contains(
            "versionName = \"6.254.0\""))
    }
}
