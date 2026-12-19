package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62520Test {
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
    fun chestScanHoist() {
        val chest = repoFile(
            "app/src/main/java/com/tuxunworld/android/ChestLogic.kt"
        ).readText()
        assertTrue(chest.contains("Chest scan hoist (v6.252.0)"))
        assertTrue(chest.contains("while (++i < chestCount)"))
        assertTrue(chest.contains("while (++i < newCount)"))
        assertTrue(!chest.contains("for (i in chest.indices)"))
        assertTrue(!chest.contains("for (i in new.indices)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 609"))
        assertTrue(gradle.contains(
            "versionName = \"6.458.0\""))
    }
}
