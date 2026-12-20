package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62640Test {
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
    fun chestHotbarScanHoist() {
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/MainActivity.kt"
        ).readText()
        assertTrue(main.contains("Chest hotbar scan hoist (v6.264.0)"))
        assertTrue(main.contains("while (++slot < hotbarCount)"))
        assertTrue(!main.contains("for (slot in state.hotbar.indices)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 626"))
        assertTrue(gradle.contains(
            "versionName = \"6.475.0\""))
    }
}
