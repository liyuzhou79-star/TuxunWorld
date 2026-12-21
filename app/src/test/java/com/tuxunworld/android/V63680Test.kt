package com.tuxunworld.android

import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63680Test {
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
    fun catalogCache() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/CreativeBag.kt"
        ).readText()
        assertTrue(src.contains("catalogCache"))
        assertSame(CreativeBag.catalog(), CreativeBag.catalog())
        assertSame(
            CreativeBag.catalog(),
            CreativeBag.itemsFor(CreativeBag.TAB_ALL, "")
        )
        assertTrue(CreativeBag.catalog().isNotEmpty())
        assertTrue(
            CreativeBag.itemsFor(CreativeBag.TAB_SEARCH, "石")
                .isNotEmpty()
        )
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 662"))
        assertTrue(gradle.contains(
            "versionName = \"6.511.0\""))
    }
}
