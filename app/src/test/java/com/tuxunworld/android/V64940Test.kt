package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64940Test {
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
    fun creativeSearchRange() {
        val cre = repoFile(
            "app/src/main/java/com/tuxunworld/android/CreativeBag.kt"
        ).readText()
        assertTrue(cre.contains("Range scan (v6.494.0)"))
        assertTrue(!cre.contains(".trim()"))
        val first = CreativeBag.catalog().first()
        val name = Items.name(first)
        assertTrue(CreativeBag.itemsFor(CreativeBag.TAB_SEARCH, "  " + name + " ").contains(first))
        assertTrue(CreativeBag.itemsFor(CreativeBag.TAB_SEARCH, "  ").size == CreativeBag.catalog().size)
        assertTrue(CreativeBag.itemsFor(CreativeBag.TAB_SEARCH, "不存在xyz不存在").isEmpty())

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 663"))
        assertTrue(gradle.contains(
            "versionName = \"6.512.0\""))
    }
}
