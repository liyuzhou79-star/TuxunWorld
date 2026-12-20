package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64140Test {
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
    fun enchantTextManual() {
        val items = repoFile(
            "app/src/main/java/com/tuxunworld/android/Items.kt"
        ).readText()
        val ench = repoFile(
            "app/src/main/java/com/tuxunworld/android/Enchant.kt"
        ).readText()
        assertTrue(items.contains("Manual build (v6.414.0)"))
        assertTrue(ench.contains("Manual build (v6.414.0)"))
        assertTrue(!items.contains("enchants." + "joinToString"))
        assertTrue(!ench.contains("parts." + "joinToString"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 652"))
        assertTrue(gradle.contains(
            "versionName = \"6.501.0\""))
    }
}
