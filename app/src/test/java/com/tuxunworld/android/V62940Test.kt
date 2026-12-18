package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62940Test {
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
    fun panelBoundsHoist() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/PanelLogic.kt"
        ).readText()
        assertTrue(src.contains("Panel bounds hoist (v6.294.0)"))
        assertTrue(src.contains("index >= layout.size"))
        assertTrue(src.contains("slot >= hotbar.size"))
        assertTrue(!src.contains(".indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 519"))
        assertTrue(gradle.contains(
            "versionName = \"6.368.0\""))
    }
}
