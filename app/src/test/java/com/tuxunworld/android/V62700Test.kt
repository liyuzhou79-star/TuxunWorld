package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62700Test {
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
    fun hudPixelScanHoist() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/HudView.kt"
        ).readText()
        assertTrue(src.contains("HUD pixel scan hoist (v6.270.0)"))
        assertTrue(src.contains("while (++r < rowCount)"))
        assertTrue(src.contains("while (++c < colCount)"))
        assertTrue(!src.contains("rows.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 567"))
        assertTrue(gradle.contains(
            "versionName = \"6.416.0\""))
    }
}
