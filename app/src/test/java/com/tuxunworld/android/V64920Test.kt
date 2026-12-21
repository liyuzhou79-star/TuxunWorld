package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64920Test {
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
    fun templateFilterCache() {
        val tem = repoFile(
            "app/src/main/java/com/tuxunworld/android/TemplateLibrary.kt"
        ).readText()
        assertTrue(tem.contains("Filter cache (v6.492.0)"))
        assertTrue(TemplateLibrary.filters().first() == "全部")
        assertTrue(TemplateLibrary.filters().contains("亚洲"))
        assertTrue(TemplateLibrary.filters() === TemplateLibrary.filters())

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 662"))
        assertTrue(gradle.contains(
            "versionName = \"6.511.0\""))
    }
}
