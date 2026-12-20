package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64880Test {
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
    fun saveNameScan() {
        val sav = repoFile(
            "app/src/main/java/com/tuxunworld/android/SaveStore.kt"
        ).readText()
        assertTrue(sav.contains("Manual scan (v6.488.0)"))
        assertTrue(!sav.contains("Regex("))
        assertTrue(SaveStore.sanitizeName("  a=b\nc  ") == "a b c")
        assertTrue(SaveStore.sanitizeName("=== ") == "未命名世界")
        assertTrue(SaveStore.sanitizeName("a".repeat(50)).length == 40)
        assertTrue(SaveStore.sanitizeName(" 世界 ") == "世界")

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 652"))
        assertTrue(gradle.contains(
            "versionName = \"6.501.0\""))
    }
}
