package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64960Test {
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
    fun templateSearchRange() {
        val tem = repoFile(
            "app/src/main/java/com/tuxunworld/android/TemplateLibrary.kt"
        ).readText()
        assertTrue(tem.contains("Range scan (v6.496.0)"))
        assertTrue(!tem.contains(".trim()"))
        assertTrue(TemplateLibrary.search(" 冰岛 ", "全部").isNotEmpty())
        assertTrue(TemplateLibrary.search("  ", "全部").size == TemplateLibrary.CATALOG.size)
        assertTrue(TemplateLibrary.search("不存在xyz不存在", "全部").isEmpty())

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 658"))
        assertTrue(gradle.contains(
            "versionName = \"6.507.0\""))
    }
}
